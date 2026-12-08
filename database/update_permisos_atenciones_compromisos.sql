-- Registrar las nuevas consultas de atención en la autorización dinámica.
BEGIN;

INSERT INTO endpoint (path, http_method, activo, publico) VALUES
    ('/atenciones/{idAtencion}/compromisos', 'GET', true, false),
    ('/atenciones/{idAtencion}/detalle-pestanas', 'GET', true, false),
    ('/atenciones/{idAtencion}/consentimiento-acuerdos', 'GET', true, false)
ON CONFLICT (path, http_method) DO UPDATE
SET activo = true,
    publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo IN ('ADMIN', 'COORDINADOR', 'PROFESIONAL', 'REVISOR')
WHERE e.path IN (
    '/atenciones/{idAtencion}/compromisos',
    '/atenciones/{idAtencion}/detalle-pestanas',
    '/atenciones/{idAtencion}/consentimiento-acuerdos'
)
  AND e.http_method = 'GET'
ON CONFLICT (idendpoint, idrol) DO NOTHING;

COMMIT;
