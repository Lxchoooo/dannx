-- RPC del panel de administración: etiquetas en uso y quitar una etiqueta de
-- una selección de fondos. Idempotente: se puede aplicar varias veces.

-- Devuelve cada etiqueta de fondos no borrados con su cantidad de usos.
create or replace function public.get_tags_in_use()
returns table (tag text, usage_count bigint)
language sql
stable
security invoker
set search_path = public, pg_temp
as $$
    select btrim(candidate.tag) as tag, count(*)::bigint as usage_count
    from public.wallpapers as w
    cross join lateral unnest(coalesce(w.tags, '{}'::text[])) as candidate(tag)
    where w.deleted_at is null
      and public.is_admin()
      and btrim(candidate.tag) <> ''
    group by btrim(candidate.tag)
    order by usage_count desc, tag asc;
$$;

revoke all on function public.get_tags_in_use() from public, anon;
grant execute on function public.get_tags_in_use() to authenticated;

-- Quita UNA etiqueta solo de los fondos indicados, en una sola sentencia.
-- Devuelve cuántos fondos cambiaron.
create or replace function public.remove_wallpaper_tag(
    p_tag text,
    p_wallpaper_ids uuid[]
)
returns integer
language sql
security invoker
set search_path = public, pg_temp
as $$
    with updated as (
        update public.wallpapers as w
        set tags = public.normalize_wallpaper_tags(
            array(
                select candidate.tag
                from unnest(coalesce(w.tags, '{}'::text[]))
                    with ordinality as candidate(tag, position)
                where lower(btrim(candidate.tag)) <> lower(btrim(p_tag))
                order by candidate.position
            )
        )
        where public.is_admin()
          and w.id = any(coalesce(p_wallpaper_ids, '{}'::uuid[]))
          and btrim(p_tag) <> ''
          and exists (
              select 1
              from unnest(coalesce(w.tags, '{}'::text[])) as existing(tag)
              where lower(btrim(existing.tag)) = lower(btrim(p_tag))
          )
        returning w.id
    )
    select count(*)::integer from updated;
$$;

revoke all on function public.remove_wallpaper_tag(text, uuid[]) from public, anon;
grant execute on function public.remove_wallpaper_tag(text, uuid[]) to authenticated;
