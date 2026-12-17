-- Equipo de Atención consulta los reportes de «Reportar caso».
-- Identificador para controlmigracion: 20261216_05_permisos_reportes_recibidos
-- Se puede repetir sin efecto.
BEGIN;

-- Solicitud que un reporte con datos completos radica en la Bandeja de reparto.
ALTER TABLE reportecaso ADD COLUMN IF NOT EXISTS idsolicitud bigint REFERENCES solicitudatencion (id);

SELECT setval(
    pg_get_serial_sequence('endpoint', 'id'),
    GREATEST(COALESCE((SELECT MAX(id) FROM endpoint), 1),
             nextval(pg_get_serial_sequence('endpoint', 'id'))),
    true
);

INSERT INTO endpoint (path, http_method, activo, publico) VALUES
    ('/reportes/recibidos', 'GET', true, false),
    ('/reportes/recibidos/*/solicitud', 'POST', true, false)
ON CONFLICT (path, http_method) DO UPDATE SET activo = true, publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id FROM endpoint e
JOIN rol r ON r.codigo IN ('ADMIN', 'COORDINADOR', 'EA_COORDINACION')
WHERE e.path IN ('/reportes/recibidos', '/reportes/recibidos/*/solicitud')
  AND e.http_method IN ('GET', 'POST')
ON CONFLICT (idendpoint, idrol) DO NOTHING;

COMMIT;
