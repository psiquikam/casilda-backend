-- Equipo de Atención consulta lo que Línea Alma le deriva.
-- Identificador para controlmigracion: 20261216_03_permisos_derivaciones_recibidas_ea
-- Se puede repetir sin efecto.
INSERT INTO endpoint (path, http_method, activo, publico) VALUES
    ('/alma/derivaciones/internas/recibidas', 'GET', true, false)
ON CONFLICT (path, http_method) DO UPDATE SET activo = true, publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id FROM endpoint e
JOIN rol r ON r.codigo IN ('ADMIN', 'COORDINADOR', 'EA_COORDINACION')
WHERE e.path = '/alma/derivaciones/internas/recibidas' AND e.http_method = 'GET'
ON CONFLICT (idendpoint, idrol) DO NOTHING;
