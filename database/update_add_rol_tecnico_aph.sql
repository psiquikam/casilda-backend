-- Agrega el rol Profesional APH (ALMA_APH, antes TECNICO_APH) en bases ya inicializadas.
-- El archivo conserva su nombre histórico para no romper guías ni pruebas que lo referencian.
-- Solo habilita GET /maestros/roles; no asigna usuarios ni permisos a otras rutas.
-- El rol se llamó TECNICO_APH hasta diciembre de 2026. Si existe con ese código, se renombra
-- y conserva sus usuarios y permisos (ver update_roles_catalogo_linea_alma.sql).
UPDATE rol
SET codigo = 'ALMA_APH',
    nombre = 'Profesional APH'
WHERE codigo = 'TECNICO_APH'
  AND NOT EXISTS (SELECT 1 FROM rol WHERE codigo = 'ALMA_APH');

INSERT INTO rol (id, codigo, nombre, activo)
SELECT COALESCE(MAX(id), 0) + 1, 'ALMA_APH', 'Profesional APH', true
FROM rol
HAVING NOT EXISTS (
    SELECT 1
    FROM rol
    WHERE codigo = 'ALMA_APH'
);

INSERT INTO endpoint (path, http_method, activo, publico)
VALUES ('/maestros/roles', 'GET', true, false)
ON CONFLICT (path, http_method) DO UPDATE
SET activo = true,
    publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo = 'ALMA_APH'
WHERE e.path = '/maestros/roles'
  AND e.http_method = 'GET'
ON CONFLICT (idendpoint, idrol) DO NOTHING;
