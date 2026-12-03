-- Adds identification types requested for Línea Alma.
-- IDs are assigned after the current maximum to avoid collisions between environments.
BEGIN;
LOCK TABLE tipoidentificacion IN SHARE ROW EXCLUSIVE MODE;

INSERT INTO tipoidentificacion (id, codigo, nombre, activo)
SELECT COALESCE((SELECT MAX(id) FROM tipoidentificacion), 0)
           + row_number() OVER (ORDER BY nuevos.codigo),
       nuevos.codigo, nuevos.nombre, true
FROM (VALUES
    ('RC', 'Registro Civil'),
    ('PEP', 'Permiso Especial de Permanencia'),
    ('SC', 'Salvoconducto de Permanencia'),
    ('CD', 'Carné Diplomático')
) AS nuevos(codigo, nombre)
ON CONFLICT (codigo) DO UPDATE
SET nombre = EXCLUDED.nombre,
    activo = true;

DO $$
DECLARE
    secuencia regclass := pg_get_serial_sequence('tipoidentificacion', 'id');
    ultimo bigint;
    utilizado boolean;
    maximo bigint;
BEGIN
    IF secuencia IS NOT NULL THEN
        EXECUTE format('SELECT last_value, is_called FROM %s', secuencia) INTO ultimo, utilizado;
        SELECT MAX(id) INTO maximo FROM tipoidentificacion;
        IF ultimo < maximo OR (ultimo = maximo AND NOT utilizado) THEN
            PERFORM setval(secuencia, maximo, true);
        END IF;
    END IF;
END $$;
COMMIT;
