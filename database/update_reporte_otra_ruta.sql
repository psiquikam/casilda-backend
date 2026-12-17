-- «Otra ruta» con «¿Cuál?» en el reporte de «Reportar caso».
-- Identificador para controlmigracion: 20261216_07_reporte_otra_ruta
-- Se puede repetir sin efecto.
ALTER TABLE reportecaso ADD COLUMN IF NOT EXISTS otra_ruta varchar(255);
