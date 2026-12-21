-- RPC de solo lectura para el panel de administración: peso del archivo
-- original de cada fondo y uso total de Storage. Idempotente.

-- Devuelve el peso de los objetos originales indicados (no incluye variantes).
create or replace function public.get_wallpaper_file_sizes(p_paths text[])
returns table (storage_path text, size_bytes bigint)
language sql
stable
security definer
set search_path = public, storage, pg_temp
as $$
    select
        o.name as storage_path,
        coalesce((o.metadata->>'size')::bigint, 0) as size_bytes
    from storage.objects as o
    where public.is_admin()
      and o.bucket_id = 'wallpapers'
      and o.name = any(coalesce(p_paths, '{}'::text[]));
$$;

revoke all on function public.get_wallpaper_file_sizes(text[]) from public, anon;
grant execute on function public.get_wallpaper_file_sizes(text[]) to authenticated;

-- Totales de Storage del proyecto (todos los buckets) y del bucket de fondos.
create or replace function public.get_storage_usage()
returns table (
    used_bytes bigint,
    object_count bigint,
    wallpaper_bytes bigint,
    wallpaper_objects bigint
)
language sql
stable
security definer
set search_path = public, storage, pg_temp
as $$
    select
        coalesce(sum(coalesce((o.metadata->>'size')::bigint, 0)), 0)::bigint as used_bytes,
        count(*)::bigint as object_count,
        coalesce(
            sum(coalesce((o.metadata->>'size')::bigint, 0))
                filter (where o.bucket_id = 'wallpapers'),
            0
        )::bigint as wallpaper_bytes,
        count(*) filter (where o.bucket_id = 'wallpapers')::bigint as wallpaper_objects
    from storage.objects as o
    where public.is_admin();
$$;

revoke all on function public.get_storage_usage() from public, anon;
grant execute on function public.get_storage_usage() to authenticated;

notify pgrst, 'reload schema';
