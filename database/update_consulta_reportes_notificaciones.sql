-- =====================================================================================================
-- Fase 2 (usuario no funcionario): HU-04 «Consultar caso», HU-06/07 correos y HU-09 aceptación de términos.
-- CUÁNDO EJECUTAR: después de desplegar el backend con estos cambios. Las columnas nuevas
-- (usuario.iphabeasdata, usuario.versionhabeasdata, cita.recordatorio_enviado_en) las crea Hibernate
-- (ddl-auto: update); este script solo registra las rutas nuevas y las autoriza al rol USUARIO.
-- Idempotente: se puede ejecutar más de una vez.
--
-- RUTAS: la persona autenticada ve únicamente sus reportes; el servicio filtra por dueño y responde 404
-- ante uno ajeno. No se dan a otros roles: quien necesite ver sus propios reportes debe tener también el rol USUARIO.
-- =====================================================================================================

BEGIN;

INSERT INTO endpoint (path, http_method, activo, publico) VALUES
    ('/reportes/mis-reportes', 'GET', true, false),
    ('/reportes/mis-reportes/*', 'GET', true, false)
ON CONFLICT (path, http_method) DO UPDATE SET activo = EXCLUDED.activo, publico = EXCLUDED.publico;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo = 'USUARIO'
WHERE (e.path, e.http_method) IN (
          ('/reportes/mis-reportes', 'GET'),
          ('/reportes/mis-reportes/*', 'GET'))
ON CONFLICT (idendpoint, idrol) DO NOTHING;

COMMIT;
