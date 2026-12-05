-- Ejecutar después de insert_catalogos_aph.sql y hotfix_catalogos_linea_alma.sql.
-- LINEA_123 se conserva para compatibilidad con atenciones y clientes anteriores.
INSERT INTO catalogoalmaitem (catalogo, codigo, etiqueta, activo) VALUES
    ('rutas-externas', 'LINEA_123_AGENCIA_MUJER', 'Línea 123 Agencia Mujer Medellín', true),
    ('rutas-externas', 'LINEA_123_MUJER_ANTIOQUIA', 'Línea 123 Mujer Antioquia', true),
    ('rutas-externas', 'MODULO_DIVERSO_123', 'Módulo Diverso Línea 123 Social', true)
ON CONFLICT (catalogo, codigo) DO UPDATE
SET etiqueta = EXCLUDED.etiqueta,
    activo = EXCLUDED.activo;
