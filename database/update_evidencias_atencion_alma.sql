-- Ejecutar después de que Hibernate cree la tabla y antes de habilitar los endpoints.
BEGIN;

INSERT INTO endpoint (path, http_method, activo, publico) VALUES
    ('/alma/atenciones-aph/{idAtencion}/evidencias', 'POST', true, false),
    ('/alma/atenciones-aph/{idAtencion}/evidencias/{idEvidencia}', 'DELETE', true, false)
ON CONFLICT (path, http_method) DO UPDATE SET activo=true, publico=false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id FROM endpoint e
JOIN rol r ON r.codigo IN ('ADMIN', 'COORDINADOR', 'TECNICO_APH')
WHERE (e.path='/alma/atenciones-aph/{idAtencion}/evidencias' AND e.http_method='POST')
   OR (e.path='/alma/atenciones-aph/{idAtencion}/evidencias/{idEvidencia}' AND e.http_method='DELETE')
ON CONFLICT (idendpoint, idrol) DO NOTHING;

COMMIT;
