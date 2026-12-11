INSERT INTO endpoint (path, http_method, activo, publico)
VALUES ('/solicitudes/acompanamiento/{id}/evidencias', 'POST', true, false)
ON CONFLICT (path, http_method) DO UPDATE SET activo = true, publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo IN ('ADMIN', 'COORDINADOR', 'PROFESIONAL', 'REVISOR', 'USUARIO')
WHERE e.path = '/solicitudes/acompanamiento/{id}/evidencias' AND e.http_method = 'POST'
ON CONFLICT (idendpoint, idrol) DO NOTHING;
