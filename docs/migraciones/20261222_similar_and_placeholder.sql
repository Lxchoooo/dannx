-- Fondo similar por pHash para la app, panel de duplicados para admin y color
-- dominante como placeholder de carga. Idempotente.

alter table public.wallpapers
    add column if not exists placeholder_color text;

comment on column public.wallpapers.placeholder_color is
    'Color dominante (#rrggbb) de la miniatura para mostrar mientras carga.';

alter table public.wallpapers
    drop constraint if exists wallpapers_placeholder_color_format;

alter table public.wallpapers
    add constraint wallpapers_placeholder_color_format
    check (placeholder_color is null or placeholder_color ~ '^#[0-9a-f]{6}$');

-- Fondos visualmente parecidos al indicado, para "Más como esto" en la app.
-- Público: solo devuelve fondos activos (ni borrados ni archivados) y columnas
-- públicas; no expone el pHash.
create or replace function public.get_similar_wallpapers(
    p_wallpaper_id uuid,
    p_limit integer default 5,
    p_max_distance integer default 24
)
returns table (
    id uuid,
    title text,
    category text,
    category_id uuid,
    storage_path text,
    author text,
    width integer,
    height integer,
    featured boolean,
    featured_position integer,
    created_at timestamptz,
    tags text[],
    created_by uuid,
    updated_at timestamptz,
    archived_at timestamptz,
    deleted_at timestamptz,
    placeholder_color text
)
language plpgsql
stable
security invoker
set search_path = public, pg_temp
as $$
declare
    v_phash text;
    v_limit integer := greatest(1, least(coalesce(p_limit, 5), 12));
    v_max integer := greatest(0, least(coalesce(p_max_distance, 24), 64));
    v_bits bit(64);
begin
    select w.phash into v_phash
    from public.wallpapers as w
    where w.id = p_wallpaper_id
      and w.deleted_at is null;
    if v_phash is null or v_phash !~ '^[0-9a-f]{16}$' then
        return;
    end if;
    v_bits := ('x' || v_phash)::bit(64);
    return query
        select w.id, w.title, w.category, w.category_id, w.storage_path,
               w.author, w.width, w.height, w.featured, w.featured_position,
               w.created_at, w.tags, w.created_by, w.updated_at, w.archived_at,
               w.deleted_at, w.placeholder_color
        from public.wallpapers as w
        where w.id <> p_wallpaper_id
          and w.phash is not null
          and w.phash ~ '^[0-9a-f]{16}$'
          and w.deleted_at is null
          and w.archived_at is null
          and bit_count((('x' || w.phash)::bit(64)) # v_bits) <= v_max
        order by bit_count((('x' || w.phash)::bit(64)) # v_bits) asc,
                 w.created_at desc, w.id asc
        limit v_limit;
end;
$$;

revoke all on function public.get_similar_wallpapers(uuid, integer, integer)
    from public;
grant execute on function public.get_similar_wallpapers(uuid, integer, integer)
    to anon, authenticated;

-- Pares de fondos activos con pHash cercano, para revisar duplicados en admin.
create or replace function public.find_duplicate_wallpapers(
    p_max_distance integer default 6,
    p_limit integer default 200
)
returns table (
    id_a uuid,
    title_a text,
    storage_path_a text,
    created_at_a timestamptz,
    placeholder_color_a text,
    id_b uuid,
    title_b text,
    storage_path_b text,
    created_at_b timestamptz,
    placeholder_color_b text,
    distance integer
)
language plpgsql
stable
security invoker
set search_path = public, pg_temp
as $$
declare
    v_max integer := greatest(0, least(coalesce(p_max_distance, 6), 64));
    v_limit integer := greatest(1, least(coalesce(p_limit, 200), 500));
begin
    if not public.is_admin() then
        return;
    end if;
    return query
        select a.id, a.title, a.storage_path, a.created_at, a.placeholder_color,
               b.id, b.title, b.storage_path, b.created_at, b.placeholder_color,
               bit_count((('x' || a.phash)::bit(64)) # (('x' || b.phash)::bit(64)))::integer as distance
        from public.wallpapers as a
        join public.wallpapers as b on a.id < b.id
        where a.phash is not null
          and a.phash ~ '^[0-9a-f]{16}$'
          and b.phash is not null
          and b.phash ~ '^[0-9a-f]{16}$'
          and a.deleted_at is null
          and b.deleted_at is null
          and a.archived_at is null
          and b.archived_at is null
          and bit_count((('x' || a.phash)::bit(64)) # (('x' || b.phash)::bit(64))) <= v_max
        order by distance asc, a.created_at desc, b.created_at desc, a.id asc, b.id asc
        limit v_limit;
end;
$$;

revoke all on function public.find_duplicate_wallpapers(integer, integer)
    from public, anon;
grant execute on function public.find_duplicate_wallpapers(integer, integer)
    to authenticated;
