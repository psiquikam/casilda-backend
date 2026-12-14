-- Evidencias de la atención APH: de un único PDF a varios archivos por atención (F1-08).
-- La tabla evidenciaatencionalma la crea Hibernate con una restricción de unicidad sobre idatencion
-- (un archivo por atención). Este script la quita: Hibernate no la elimina por su cuenta.
-- Es idempotente: si la tabla o la restricción no existen, no hace nada.
-- Los permisos de las rutas de evidencias quedan en update_roles_catalogo_linea_alma.sql.
-- Contiene un bloque DO: ejecutarlo con psql, no partirlo por punto y coma.
-- Ejecutar: psql -1 -v ON_ERROR_STOP=1 -f update_evidencias_multiples_alma.sql
DO $$
DECLARE
    restriccion record;
BEGIN
    IF to_regclass('evidenciaatencionalma') IS NULL THEN
        RETURN;
    END IF;
    FOR restriccion IN
        SELECT con.conname
        FROM pg_constraint con
        JOIN pg_attribute att ON att.attrelid = con.conrelid AND att.attnum = con.conkey[1]
        WHERE con.conrelid = to_regclass('evidenciaatencionalma')
          AND con.contype = 'u'
          AND array_length(con.conkey, 1) = 1
          AND att.attname = 'idatencion'
    LOOP
        EXECUTE format('ALTER TABLE evidenciaatencionalma DROP CONSTRAINT %I', restriccion.conname);
    END LOOP;
    CREATE INDEX IF NOT EXISTS idx_evidenciaatencionalma_atencion ON evidenciaatencionalma (idatencion);
END $$;
