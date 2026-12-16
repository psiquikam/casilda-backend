-- Equipo de Atención consulta lo que Línea Alma le deriva.
-- Identificador para controlmigracion: 20261216_03_permisos_derivaciones_recibidas_ea
-- COORDINADOR no entra: la matriz de Línea Alma solo le deja remitir (update_roles_catalogo_linea_alma.sql).
-- Requiere update_roles_catalogo_linea_alma.sql. Se puede repetir sin efecto.
SELECT setval(
    pg_get_serial_sequence('endpoint', 'id'),
    GREATEST(COALESCE((SELECT MAX(id) FROM endpoint), 1),
             nextval(pg_get_serial_sequence('endpoint', 'id'))),
    true
);

INSERT INTO endpoint (path, http_method, activo, publico) VALUES
    ('/alma/derivaciones/internas/recibidas', 'GET', true, false)
ON CONFLICT (path, http_method) DO UPDATE SET activo = true, publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id FROM endpoint e
JOIN rol r ON r.codigo IN ('ADMIN', 'EA_COORDINACION')
WHERE e.path = '/alma/derivaciones/internas/recibidas' AND e.http_method = 'GET'
ON CONFLICT (idendpoint, idrol) DO NOTHING;
