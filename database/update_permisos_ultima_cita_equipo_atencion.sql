-- Registra la consulta sin modificar los roles ni los permisos existentes.
BEGIN;

LOCK TABLE endpoint IN SHARE ROW EXCLUSIVE MODE;
SELECT setval(
    pg_get_serial_sequence('endpoint', 'id'),
    GREATEST(COALESCE(pg_sequence_last_value(pg_get_serial_sequence('endpoint', 'id')::regclass), 0),
             COALESCE((SELECT MAX(id) FROM endpoint), 0), 1),
    true
);

INSERT INTO endpoint (path, http_method, activo, publico)
VALUES ('/solicitudes/acompanamiento/{id}/ultima-cita', 'GET', true, false)
ON CONFLICT (path, http_method) DO NOTHING;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo IN ('ADMIN', 'COORDINADOR', 'PROFESIONAL', 'REVISOR')
WHERE e.path = '/solicitudes/acompanamiento/{id}/ultima-cita'
  AND e.http_method = 'GET'
ON CONFLICT (idendpoint, idrol) DO NOTHING;

COMMIT;
