-- Hash perceptual (dHash 64 bits en hexadecimal) para detectar duplicados y
-- casi duplicados antes de publicar. Idempotente: se puede aplicar varias veces.

alter table public.wallpapers
    add column if not exists phash text;

comment on column public.wallpapers.phash is
    'dHash 64 bits (16 hex, minúsculas) de la miniatura 540x960; null hasta calcularlo.';

alter table public.wallpapers
    drop constraint if exists wallpapers_phash_format;

alter table public.wallpapers
    add constraint wallpapers_phash_format
    check (phash is null or phash ~ '^[0-9a-f]{16}$');

-- Búsqueda por distancia de Hamming entre hashes. Solo administradores:
-- devuelve id, título, ruta, hash y distancia (0 = idéntico, máx. 64).
create or replace function public.find_similar_wallpapers(
    p_hash text,
    p_max_distance integer default 8,
    p_limit integer default 3,
    p_exclude_ids uuid[] default '{}'::uuid[]
)
returns table (
    id uuid,
    title text,
    storage_path text,
    phash text,
    distance integer
)
language plpgsql
stable
security invoker
set search_path = public, pg_temp
as $$
declare
    v_bits bit(64);
    v_max integer := greatest(0, least(coalesce(p_max_distance, 8), 64));
    v_limit integer := greatest(1, least(coalesce(p_limit, 3), 20));
begin
    if not public.is_admin() then
        return;
    end if;
    if lower(btrim(coalesce(p_hash, ''))) !~ '^[0-9a-f]{16}$' then
        return;
    end if;
    v_bits := ('x' || lower(btrim(p_hash)))::bit(64);
    return query
        select w.id,
               w.title,
               w.storage_path,
               w.phash,
               bit_count((('x' || w.phash)::bit(64)) # v_bits)::integer as distance
        from public.wallpapers as w
        where w.phash is not null
          and w.phash ~ '^[0-9a-f]{16}$'
          and w.deleted_at is null
          and not (w.id = any(coalesce(p_exclude_ids, '{}'::uuid[])))
          and bit_count((('x' || w.phash)::bit(64)) # v_bits) <= v_max
        order by distance asc, w.title asc nulls last, w.id asc
        limit v_limit;
end;
$$;

revoke all on function public.find_similar_wallpapers(text, integer, integer, uuid[])
    from public, anon;
grant execute on function public.find_similar_wallpapers(text, integer, integer, uuid[])
    to authenticated;
