-- Reportes de «Reportar caso» que ya llegaron a la bandeja de APH: no se muestran en «Reportes» de Equipo de Atención.
-- Identificador para controlmigracion: 20261216_08_reporte_remitido_linea_alma
-- Se puede repetir sin efecto.
ALTER TABLE reportecaso ADD COLUMN IF NOT EXISTS remitido_linea_alma boolean NOT NULL DEFAULT false;
