-- Adds identification types requested for Línea Alma.
-- IDs are assigned after the current maximum to avoid collisions between environments.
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
