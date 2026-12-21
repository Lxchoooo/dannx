-- La política pública de fondos debe exponer solo los activos. Existía además
-- una política permisiva "wallpapers_read_all" (true) que anulaba la
-- restricción y dejaba leer papelera y archivados con la clave anónima.
drop policy if exists "wallpapers_read_all" on public.wallpapers;
