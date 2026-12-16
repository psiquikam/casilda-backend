-- Catálogo de roles y matriz de permisos de Línea Alma (F1-06).
--
-- Qué hace:
--   1. Renombra el rol TECNICO_APH a ALMA_APH y conserva sus usuarios y permisos.
--   2. Crea ALMA_PSICOLOGIA, asegura ALMA_COORDINACION y crea EA_COORDINACION si falta
--      (lo usa la remisión a APH desde Equipo de Atención y ningún otro script lo creaba).
--   3. Deja la matriz de permisos de las rutas /alma/* tal como la decidió el Tech Lead:
--      PROFESIONAL y COORDINADOR salen de Línea Alma; ADMIN tiene acceso completo;
--      ALMA_COORDINACION y REVISOR solo leen, incluida la auditoría (GET /alma/auditoria).
--
-- No asigna usuarios a ningún rol. De POST /alma/remisiones-aph solo asegura ADMIN y EA_COORDINACION:
-- los pasos anteriores conceden esa ruta a EA_COORDINACION únicamente si el rol ya existe, y en una
-- base nueva lo crea este script. Los demás roles de origen (SPyB, UAD) siguen como estaban.
--
-- Es idempotente. Debe correr DESPUÉS de todos los scripts de permisos de Línea Alma
-- (migration_alma_aph.sql, update_permisos_*, migration_primer_contacto_psicologia.sql, etc.).
-- Si más adelante se vuelve a ejecutar alguno de esos scripts, hay que volver a ejecutar este,
-- porque los anteriores agregan permisos a PROFESIONAL y COORDINADOR.
-- Ejecutar en una sola transacción: psql -1 -v ON_ERROR_STOP=1 -f update_roles_catalogo_linea_alma.sql

-- 1. TECNICO_APH pasa a llamarse ALMA_APH.
UPDATE rol
SET codigo = 'ALMA_APH',
    nombre = 'Profesional APH'
WHERE codigo = 'TECNICO_APH'
  AND NOT EXISTS (SELECT 1 FROM rol WHERE codigo = 'ALMA_APH');

-- Si por una ejecución parcial existen los dos, las asignaciones del viejo pasan al nuevo y el viejo se elimina.
INSERT INTO usuariorol (idusuario, idrol)
SELECT ur.idusuario, nuevo.id
FROM usuariorol ur
JOIN rol viejo ON viejo.id = ur.idrol AND viejo.codigo = 'TECNICO_APH'
JOIN rol nuevo ON nuevo.codigo = 'ALMA_APH'
WHERE NOT EXISTS (
    SELECT 1 FROM usuariorol ya WHERE ya.idusuario = ur.idusuario AND ya.idrol = nuevo.id
);

UPDATE usuario u
SET idrol = nuevo.id
FROM rol viejo, rol nuevo
WHERE viejo.codigo = 'TECNICO_APH'
  AND nuevo.codigo = 'ALMA_APH'
  AND u.idrol = viejo.id;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT er.idendpoint, nuevo.id
FROM endpointrole er
JOIN rol viejo ON viejo.id = er.idrol AND viejo.codigo = 'TECNICO_APH'
JOIN rol nuevo ON nuevo.codigo = 'ALMA_APH'
ON CONFLICT (idendpoint, idrol) DO NOTHING;

DELETE FROM usuariorol WHERE idrol IN (SELECT id FROM rol WHERE codigo = 'TECNICO_APH');
DELETE FROM endpointrole WHERE idrol IN (SELECT id FROM rol WHERE codigo = 'TECNICO_APH');
DELETE FROM rol WHERE codigo = 'TECNICO_APH';

-- 2. Roles.
INSERT INTO rol (id, codigo, nombre, activo)
SELECT COALESCE(MAX(id), 0) + 1, 'ALMA_APH', 'Profesional APH', true
FROM rol
HAVING NOT EXISTS (SELECT 1 FROM rol WHERE codigo = 'ALMA_APH');

INSERT INTO rol (id, codigo, nombre, activo)
SELECT COALESCE(MAX(id), 0) + 1, 'ALMA_PSICOLOGIA', 'Psicología Línea Alma', true
FROM rol
HAVING NOT EXISTS (SELECT 1 FROM rol WHERE codigo = 'ALMA_PSICOLOGIA');

INSERT INTO rol (id, codigo, nombre, activo)
SELECT COALESCE(MAX(id), 0) + 1, 'ALMA_COORDINACION', 'Coordinación Alma', true
FROM rol
HAVING NOT EXISTS (SELECT 1 FROM rol WHERE codigo = 'ALMA_COORDINACION');

INSERT INTO rol (id, codigo, nombre, activo)
SELECT COALESCE(MAX(id), 0) + 1, 'EA_COORDINACION', 'Coordinación Equipo de Atención', true
FROM rol
HAVING NOT EXISTS (SELECT 1 FROM rol WHERE codigo = 'EA_COORDINACION');

UPDATE rol
SET activo = true
WHERE codigo IN ('ALMA_APH', 'ALMA_PSICOLOGIA', 'ALMA_COORDINACION');

-- 3. Lo que ALMA_APH ya podía leer fuera de /alma (maestros) también lo leen Psicología y Coordinación.
INSERT INTO endpointrole (idendpoint, idrol)
SELECT er.idendpoint, nuevo.id
FROM endpointrole er
JOIN rol aph ON aph.id = er.idrol AND aph.codigo = 'ALMA_APH'
JOIN endpoint e ON e.id = er.idendpoint AND e.path NOT LIKE '/alma/%' AND e.http_method = 'GET'
JOIN rol nuevo ON nuevo.codigo IN ('ALMA_PSICOLOGIA', 'ALMA_COORDINACION')
ON CONFLICT (idendpoint, idrol) DO NOTHING;

-- 4. ADMIN también puede remitir a APH. EA_COORDINACION recibe aquí el permiso que
--    migration_alma_aph.sql e initial_data.sql solo le dan si el rol ya existía cuando corrieron.
--    Los demás roles de esta ruta no se tocan.
INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo IN ('ADMIN', 'EA_COORDINACION')
WHERE e.path = '/alma/remisiones-aph' AND e.http_method = 'POST'
ON CONFLICT (idendpoint, idrol) DO NOTHING;

-- 5. Matriz de permisos de /alma/*. Una fila por ruta, método y rol.
DROP TABLE IF EXISTS matriz_permisos_alma;
CREATE TEMPORARY TABLE matriz_permisos_alma (
    path VARCHAR(255) NOT NULL,
    http_method VARCHAR(10) NOT NULL,
    codigo_rol VARCHAR(50) NOT NULL
);

INSERT INTO matriz_permisos_alma (path, http_method, codigo_rol) VALUES
    ('/alma/atenciones-aph', 'POST', 'ADMIN'),
    ('/alma/atenciones-aph', 'POST', 'ALMA_APH'),
    ('/alma/atenciones-aph/{idAtencion}', 'GET', 'ADMIN'),
    ('/alma/atenciones-aph/{idAtencion}', 'GET', 'ALMA_APH'),
    ('/alma/atenciones-aph/{idAtencion}', 'GET', 'ALMA_PSICOLOGIA'),
    ('/alma/atenciones-aph/{idAtencion}', 'GET', 'ALMA_COORDINACION'),
    ('/alma/atenciones-aph/{idAtencion}', 'GET', 'REVISOR'),
    ('/alma/atenciones-aph/{idAtencion}', 'PATCH', 'ADMIN'),
    ('/alma/atenciones-aph/{idAtencion}', 'PATCH', 'ALMA_APH'),
    ('/alma/atenciones-aph/{idAtencion}/evidencias', 'POST', 'ADMIN'),
    ('/alma/atenciones-aph/{idAtencion}/evidencias', 'POST', 'ALMA_APH'),
    ('/alma/atenciones-aph/{idAtencion}/evidencias/{idEvidencia}', 'DELETE', 'ADMIN'),
    ('/alma/atenciones-aph/{idAtencion}/evidencias/{idEvidencia}', 'DELETE', 'ALMA_APH'),
    ('/alma/atenciones-aph/{idAtencion}/triaje', 'PUT', 'ADMIN'),
    ('/alma/atenciones-aph/{idAtencion}/triaje', 'PUT', 'ALMA_APH'),
    ('/alma/atenciones-aph/{idAtencion}/derivaciones/psicologia', 'POST', 'ADMIN'),
    ('/alma/atenciones-aph/{idAtencion}/derivaciones/psicologia', 'POST', 'ALMA_APH'),
    ('/alma/atenciones-aph/{idAtencion}/cierre', 'POST', 'ADMIN'),
    ('/alma/atenciones-aph/{idAtencion}/cierre', 'POST', 'ALMA_APH'),
    ('/alma/bandeja/aph', 'GET', 'ADMIN'),
    ('/alma/bandeja/aph', 'GET', 'ALMA_APH'),
    ('/alma/bandeja/aph', 'GET', 'ALMA_COORDINACION'),
    ('/alma/bandeja/aph', 'GET', 'REVISOR'),
    ('/alma/bandeja/aph/{idAtencion}/tomar', 'POST', 'ADMIN'),
    ('/alma/bandeja/aph/{idAtencion}/tomar', 'POST', 'ALMA_APH'),
    ('/alma/contenciones-post-cierre', 'POST', 'ADMIN'),
    ('/alma/contenciones-post-cierre', 'POST', 'ALMA_APH'),
    ('/alma/contenciones-post-cierre', 'POST', 'ALMA_PSICOLOGIA'),
    ('/alma/derivaciones/internas', 'GET', 'ADMIN'),
    ('/alma/derivaciones/internas', 'GET', 'ALMA_APH'),
    ('/alma/derivaciones/internas', 'GET', 'ALMA_PSICOLOGIA'),
    ('/alma/derivaciones/internas', 'GET', 'ALMA_COORDINACION'),
    ('/alma/derivaciones/internas', 'GET', 'REVISOR'),
    ('/alma/derivaciones/internas', 'POST', 'ADMIN'),
    ('/alma/derivaciones/internas', 'POST', 'ALMA_APH'),
    ('/alma/derivaciones/internas', 'POST', 'ALMA_PSICOLOGIA'),
    ('/alma/derivaciones/internas/{idDerivacion}', 'PATCH', 'ADMIN'),
    ('/alma/derivaciones/internas/{idDerivacion}', 'PATCH', 'ALMA_APH'),
    ('/alma/derivaciones/internas/{idDerivacion}', 'PATCH', 'ALMA_PSICOLOGIA'),
    ('/alma/derivaciones/internas/{idDerivacion}/seguimientos', 'POST', 'ADMIN'),
    ('/alma/derivaciones/internas/{idDerivacion}/seguimientos', 'POST', 'ALMA_APH'),
    ('/alma/derivaciones/internas/{idDerivacion}/seguimientos', 'POST', 'ALMA_PSICOLOGIA'),
    ('/alma/rutas-externas', 'GET', 'ADMIN'),
    ('/alma/rutas-externas', 'GET', 'ALMA_APH'),
    ('/alma/rutas-externas', 'GET', 'ALMA_PSICOLOGIA'),
    ('/alma/rutas-externas', 'GET', 'ALMA_COORDINACION'),
    ('/alma/rutas-externas', 'GET', 'REVISOR'),
    ('/alma/rutas-externas', 'POST', 'ADMIN'),
    ('/alma/rutas-externas', 'POST', 'ALMA_APH'),
    ('/alma/rutas-externas', 'POST', 'ALMA_PSICOLOGIA'),
    ('/alma/rutas-externas/{idRuta}', 'PATCH', 'ADMIN'),
    ('/alma/rutas-externas/{idRuta}', 'PATCH', 'ALMA_APH'),
    ('/alma/rutas-externas/{idRuta}', 'PATCH', 'ALMA_PSICOLOGIA'),
    ('/alma/rutas-externas/{idRuta}/seguimientos', 'POST', 'ADMIN'),
    ('/alma/rutas-externas/{idRuta}/seguimientos', 'POST', 'ALMA_APH'),
    ('/alma/rutas-externas/{idRuta}/seguimientos', 'POST', 'ALMA_PSICOLOGIA'),
    ('/alma/personas/consulta', 'GET', 'ADMIN'),
    ('/alma/personas/consulta', 'GET', 'ALMA_APH'),
    ('/alma/personas/consulta', 'GET', 'ALMA_PSICOLOGIA'),
    ('/alma/personas/consulta', 'GET', 'ALMA_COORDINACION'),
    ('/alma/personas/consulta', 'GET', 'REVISOR'),
    ('/alma/auditoria', 'GET', 'ADMIN'),
    ('/alma/auditoria', 'GET', 'ALMA_COORDINACION'),
    ('/alma/auditoria', 'GET', 'REVISOR'),
    ('/alma/bandeja/psicologia', 'GET', 'ADMIN'),
    ('/alma/bandeja/psicologia', 'GET', 'ALMA_PSICOLOGIA'),
    ('/alma/bandeja/psicologia', 'GET', 'ALMA_COORDINACION'),
    ('/alma/bandeja/psicologia', 'GET', 'REVISOR'),
    ('/alma/bandeja/psicologia/{idAtencion}/tomar', 'POST', 'ADMIN'),
    ('/alma/bandeja/psicologia/{idAtencion}/tomar', 'POST', 'ALMA_PSICOLOGIA'),
    ('/alma/bandeja/psicologia/{idAtencion}/liberar', 'POST', 'ADMIN'),
    ('/alma/bandeja/psicologia/{idAtencion}/liberar', 'POST', 'ALMA_PSICOLOGIA'),
    ('/alma/psicologia/notificaciones', 'GET', 'ADMIN'),
    ('/alma/psicologia/notificaciones', 'GET', 'ALMA_PSICOLOGIA'),
    ('/alma/psicologia/notificaciones', 'GET', 'ALMA_COORDINACION'),
    ('/alma/psicologia/notificaciones', 'GET', 'REVISOR'),
    ('/alma/psicologia/novedades/{idAtencion}', 'GET', 'ADMIN'),
    ('/alma/psicologia/novedades/{idAtencion}', 'GET', 'ALMA_PSICOLOGIA'),
    ('/alma/psicologia/novedades/{idAtencion}', 'GET', 'ALMA_COORDINACION'),
    ('/alma/psicologia/novedades/{idAtencion}', 'GET', 'REVISOR'),
    ('/alma/psicologia/novedades/{idAtencion}/intentos', 'GET', 'ADMIN'),
    ('/alma/psicologia/novedades/{idAtencion}/intentos', 'GET', 'ALMA_PSICOLOGIA'),
    ('/alma/psicologia/novedades/{idAtencion}/intentos', 'GET', 'ALMA_COORDINACION'),
    ('/alma/psicologia/novedades/{idAtencion}/intentos', 'GET', 'REVISOR'),
    ('/alma/psicologia/novedades/{idAtencion}/intentos', 'POST', 'ADMIN'),
    ('/alma/psicologia/novedades/{idAtencion}/intentos', 'POST', 'ALMA_PSICOLOGIA'),
    ('/alma/psicologia/novedades/{idAtencion}/persona', 'PATCH', 'ADMIN'),
    ('/alma/psicologia/novedades/{idAtencion}/persona', 'PATCH', 'ALMA_PSICOLOGIA'),
    ('/alma/psicologia/novedades/{idAtencion}/primer-contacto', 'POST', 'ADMIN'),
    ('/alma/psicologia/novedades/{idAtencion}/primer-contacto', 'POST', 'ALMA_PSICOLOGIA'),
    ('/alma/psicologia/recontactos', 'GET', 'ADMIN'),
    ('/alma/psicologia/recontactos', 'GET', 'ALMA_PSICOLOGIA'),
    ('/alma/psicologia/recontactos', 'GET', 'ALMA_COORDINACION'),
    ('/alma/psicologia/recontactos', 'GET', 'REVISOR'),
    ('/alma/psicologia/recontactos/{idAtencion}/resolucion', 'GET', 'ADMIN'),
    ('/alma/psicologia/recontactos/{idAtencion}/resolucion', 'GET', 'ALMA_PSICOLOGIA'),
    ('/alma/psicologia/recontactos/{idAtencion}/resolucion', 'GET', 'ALMA_COORDINACION'),
    ('/alma/psicologia/recontactos/{idAtencion}/resolucion', 'GET', 'REVISOR'),
    ('/alma/psicologia/recontactos/{idAtencion}/resolucion', 'POST', 'ADMIN'),
    ('/alma/psicologia/recontactos/{idAtencion}/resolucion', 'POST', 'ALMA_PSICOLOGIA');

SELECT setval(
    pg_get_serial_sequence('endpoint', 'id'),
    GREATEST(COALESCE((SELECT MAX(id) FROM endpoint), 1),
             nextval(pg_get_serial_sequence('endpoint', 'id'))),
    true
);

INSERT INTO endpoint (path, http_method, activo, publico)
SELECT DISTINCT m.path, m.http_method, true, false
FROM matriz_permisos_alma m
ON CONFLICT (path, http_method) DO UPDATE
SET activo = true,
    publico = false;

-- La matriz manda: se quitan los permisos anteriores de estas rutas (incluidos PROFESIONAL y COORDINADOR)
-- y se dejan solo los de la tabla.
DELETE FROM endpointrole er
USING endpoint e
WHERE er.idendpoint = e.id
  AND EXISTS (
      SELECT 1 FROM matriz_permisos_alma m
      WHERE m.path = e.path AND m.http_method = e.http_method
  );

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM matriz_permisos_alma m
JOIN endpoint e ON e.path = m.path AND e.http_method = m.http_method
JOIN rol r ON r.codigo = m.codigo_rol
ON CONFLICT (idendpoint, idrol) DO NOTHING;

DROP TABLE matriz_permisos_alma;
