-- PLANTILLA. Carga inicial de roles de Línea Alma por lista de correos.
--
-- Este archivo NO trae datos reales y tal como está no asigna nada: los correos de ejemplo usan el
-- dominio reservado «example.invalid» y el script se detiene si encuentra alguno sin reemplazar.
--
-- Cómo usarla:
--   1. Copiar el archivo fuera del repositorio (la copia con correos reales no se sube a Git).
--   2. Reemplazar las filas de ejemplo del bloque «LISTA» por una fila por persona y rol.
--      Una persona con dos roles lleva dos filas.
--   3. Ejecutar DESPUÉS de update_roles_catalogo_linea_alma.sql, en una sola transacción:
--        psql -1 -v ON_ERROR_STOP=1 -f copia_asignacion_roles.sql
--   4. Revisar el resumen que imprime al final.
--
-- Qué hace:
--   - Solo admite los roles ALMA_APH, ALMA_PSICOLOGIA, ALMA_COORDINACION y REVISOR.
--   - Solo agrega filas a usuariorol. No crea usuarios, no quita roles y no cambia el rol principal
--     (usuario.idrol) de quien ya tiene uno; a quien no tiene rol principal le pone el primero de la lista.
--   - Se detiene sin cambiar nada si un correo no existe, si el usuario está inactivo o si el rol no es
--     de la lista admitida.
--   - Es idempotente: volver a ejecutarla con la misma lista no duplica asignaciones.
--
-- Para el día a día no hace falta este script: un ADMIN asigna estos roles desde la gestión de
-- usuarios (POST y PUT /usuarios, con los identificadores de GET /maestros/roles).
-- Contiene un bloque DO: ejecutarlo con psql, no partirlo por punto y coma.

DROP TABLE IF EXISTS asignacion_roles_alma;
CREATE TEMPORARY TABLE asignacion_roles_alma (
    orden SERIAL,
    correo VARCHAR(255) NOT NULL,
    codigo_rol VARCHAR(50) NOT NULL
);

-- LISTA: reemplazar estas filas. Correo tal como está en usuario.email y código del rol.
INSERT INTO asignacion_roles_alma (correo, codigo_rol) VALUES
    ('CORREO_APH_1@example.invalid', 'ALMA_APH'),
    ('CORREO_PSICOLOGIA_1@example.invalid', 'ALMA_PSICOLOGIA'),
    ('CORREO_COORDINACION_1@example.invalid', 'ALMA_COORDINACION'),
    ('CORREO_REVISOR_1@example.invalid', 'REVISOR');

DO $$
DECLARE
    problema TEXT;
BEGIN
    IF EXISTS (SELECT 1 FROM asignacion_roles_alma WHERE lower(correo) LIKE '%@example.invalid') THEN
        RAISE EXCEPTION 'La plantilla todavía tiene correos de ejemplo. Reemplace el bloque LISTA.';
    END IF;

    SELECT string_agg(DISTINCT a.codigo_rol, ', ') INTO problema
    FROM asignacion_roles_alma a
    WHERE a.codigo_rol NOT IN ('ALMA_APH', 'ALMA_PSICOLOGIA', 'ALMA_COORDINACION', 'REVISOR');
    IF problema IS NOT NULL THEN
        RAISE EXCEPTION 'Roles no admitidos por esta plantilla: %', problema;
    END IF;

    SELECT string_agg(DISTINCT a.codigo_rol, ', ') INTO problema
    FROM asignacion_roles_alma a
    WHERE NOT EXISTS (SELECT 1 FROM rol r WHERE r.codigo = a.codigo_rol AND r.activo);
    IF problema IS NOT NULL THEN
        RAISE EXCEPTION 'Roles que no existen o están inactivos (¿corrió update_roles_catalogo_linea_alma.sql?): %',
            problema;
    END IF;

    SELECT string_agg(DISTINCT a.correo, ', ') INTO problema
    FROM asignacion_roles_alma a
    WHERE NOT EXISTS (SELECT 1 FROM usuario u WHERE lower(u.email) = lower(trim(a.correo)));
    IF problema IS NOT NULL THEN
        RAISE EXCEPTION 'Correos sin usuario: %', problema;
    END IF;

    SELECT string_agg(DISTINCT a.correo, ', ') INTO problema
    FROM asignacion_roles_alma a
    JOIN usuario u ON lower(u.email) = lower(trim(a.correo))
    WHERE u.activo IS NOT TRUE;
    IF problema IS NOT NULL THEN
        RAISE EXCEPTION 'Usuarios inactivos: %', problema;
    END IF;
END $$;

INSERT INTO usuariorol (idusuario, idrol)
SELECT DISTINCT u.id, r.id
FROM asignacion_roles_alma a
JOIN usuario u ON lower(u.email) = lower(trim(a.correo))
JOIN rol r ON r.codigo = a.codigo_rol
WHERE NOT EXISTS (
    SELECT 1 FROM usuariorol ya WHERE ya.idusuario = u.id AND ya.idrol = r.id
);

UPDATE usuario u
SET idrol = primero.idrol
FROM (
    SELECT DISTINCT ON (u2.id) u2.id AS idusuario, r.id AS idrol
    FROM asignacion_roles_alma a
    JOIN usuario u2 ON lower(u2.email) = lower(trim(a.correo))
    JOIN rol r ON r.codigo = a.codigo_rol
    ORDER BY u2.id, a.orden
) primero
WHERE u.id = primero.idusuario
  AND u.idrol IS NULL;

-- Resumen: roles de Línea Alma que tiene cada persona de la lista.
SELECT u.email, string_agg(r.codigo, ', ' ORDER BY r.codigo) AS roles_linea_alma
FROM usuario u
JOIN usuariorol ur ON ur.idusuario = u.id
JOIN rol r ON r.id = ur.idrol
WHERE r.codigo IN ('ALMA_APH', 'ALMA_PSICOLOGIA', 'ALMA_COORDINACION', 'REVISOR')
  AND lower(u.email) IN (SELECT lower(trim(correo)) FROM asignacion_roles_alma)
GROUP BY u.email
ORDER BY u.email;

DROP TABLE asignacion_roles_alma;
