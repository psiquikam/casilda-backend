-- Ejecutar después del arranque con Hibernate ddl-auto=update: las entidades
-- crean las tablas, columnas, claves y campos de auditoría.
-- Verificar los errores de actualización de esquema antes de ejecutar este script.
-- El valor por defecto de tipo conserva los consentimientos iniciales existentes.
BEGIN;
UPDATE public.archivoconsentimiento SET tipo = 'INICIAL' WHERE tipo IS NULL;

LOCK TABLE public.lugarocurrencia IN SHARE ROW EXCLUSIVE MODE;
INSERT INTO public.lugarocurrencia (id, nombre)
SELECT COALESCE(MAX(id), 0) + 1, 'No ocurrió dentro de las actividades misionales o institucionales'
FROM public.lugarocurrencia
HAVING NOT EXISTS (
    SELECT 1 FROM public.lugarocurrencia
    WHERE nombre = 'No ocurrió dentro de las actividades misionales o institucionales'
);
COMMIT;
