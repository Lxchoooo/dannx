-- Pruebas de seguridad y RLS para los fondos, el pHash y las funciones
-- públicas/admin. Todo corre en una transacción que termina en ROLLBACK, así
-- que no deja filas de prueba. Cualquier comprobación fallida levanta una
-- excepción (HTTP 400) y también revierte. La última sentencia devuelve la fila
-- de control que busca el workflow.

begin;

insert into public.wallpapers (id, title, storage_path, phash, placeholder_color)
values
    ('00000000-0000-4000-8000-000000000101', 'Verificación origen', '__checks__/origin.png', '0000000000000000', '#112233'),
    ('00000000-0000-4000-8000-000000000102', 'Verificación vecino', '__checks__/neighbor.png', '0000000000000003', '#223344'),
    ('00000000-0000-4000-8000-000000000104', 'Verificación lejano', '__checks__/far.png', 'ffffffffffffffff', '#334455');

insert into public.wallpapers (id, title, storage_path, phash, placeholder_color, archived_at)
values
    ('00000000-0000-4000-8000-000000000103', 'Verificación archivado', '__checks__/archived.png', '0000000000000001', '#445566', now());

insert into public.wallpapers (id, title, storage_path, phash, placeholder_color, deleted_at)
values
    ('00000000-0000-4000-8000-000000000105', 'Verificación borrado', '__checks__/deleted.png', '0000000000000000', '#556677', now());

-- Restricciones de formato de ambos metadatos.
do $$
begin
    begin
        insert into public.wallpapers (title, storage_path, phash)
        values ('Verificación hash inválido', '__checks__/bad-hash.png', 'no-es-hash');
        raise exception 'Se aceptó un phash con formato inválido';
    exception
        when check_violation then null;
    end;
    begin
        insert into public.wallpapers (title, storage_path, placeholder_color)
        values ('Verificación color inválido', '__checks__/bad-color.png', 'rojo');
        raise exception 'Se aceptó un placeholder_color con formato inválido';
    exception
        when check_violation then null;
    end;
end;
$$;

-- Rol anónimo: solo ve fondos activos, puede pedir similares sin exponer el
-- hash y no puede ejecutar la RPC de duplicados del panel.
do $$
declare
    v_active integer;
    v_similar_count integer;
    v_similar_ids uuid[];
    v_has_phash boolean;
    v_denied boolean := false;
begin
    execute 'set local role anon';

    select count(*) into v_active
    from public.wallpapers
    where id in (
        '00000000-0000-4000-8000-000000000101',
        '00000000-0000-4000-8000-000000000102',
        '00000000-0000-4000-8000-000000000103',
        '00000000-0000-4000-8000-000000000105'
    );
    if v_active <> 2 then
        raise exception 'El rol anónimo vio % filas en vez de 2 fondos activos', v_active;
    end if;

    select count(*),
           array_agg(id),
           bool_or((to_jsonb(t) ? 'phash'))
    into v_similar_count, v_similar_ids, v_has_phash
    from public.get_similar_wallpapers(
        '00000000-0000-4000-8000-000000000101', 5, 8
    ) as t;
    if v_similar_count <> 1
        or v_similar_ids is distinct from array['00000000-0000-4000-8000-000000000102'::uuid]
        or coalesce(v_has_phash, false) then
        raise exception 'get_similar_wallpapers devolvió % filas (%): %', v_similar_count, v_similar_ids, v_has_phash;
    end if;

    begin
        perform 1 from public.find_duplicate_wallpapers(6, 200);
    exception
        when insufficient_privilege then v_denied := true;
    end;
    if not v_denied then
        raise exception 'El rol anónimo pudo ejecutar find_duplicate_wallpapers';
    end if;

    execute 'reset role';
end;
$$;

-- Usuario autenticado sin rol admin: la RPC responde vacío.
do $$
begin
    perform set_config(
        'request.jwt.claims',
        json_build_object('sub', '00000000-0000-4000-8000-000000000999')::text,
        true
    );
    perform set_config(
        'request.jwt.claim.sub',
        '00000000-0000-4000-8000-000000000999',
        true
    );
    execute 'set local role authenticated';

    if exists (
        select 1
        from public.find_duplicate_wallpapers(6, 200)
    ) then
        raise exception 'Un usuario no admin pudo listar duplicados';
    end if;

    execute 'reset role';
end;
$$;

-- Administrador: ve solo el par activo cercano, no archivados ni borrados.
do $$
declare
    v_admin uuid;
    v_pair integer;
begin
    select user_id into v_admin from public.admins order by created_at limit 1;
    if v_admin is null then
        raise notice 'Sin administrador: se omite la prueba de duplicados admin';
        return;
    end if;

    perform set_config(
        'request.jwt.claims',
        json_build_object('sub', v_admin)::text,
        true
    );
    perform set_config('request.jwt.claim.sub', v_admin::text, true);
    execute 'set local role authenticated';

    select count(*) into v_pair
    from public.find_duplicate_wallpapers(6, 200) as d
    where d.id_a = '00000000-0000-4000-8000-000000000101'
      and d.id_b = '00000000-0000-4000-8000-000000000102'
      and d.distance = 2;
    if v_pair <> 1 then
        raise exception 'find_duplicate_wallpapers no devolvió el par cercano esperado (%)', v_pair;
    end if;

    execute 'reset role';
end;
$$;

rollback;

select 'seguridad SQL verificada' as result;
