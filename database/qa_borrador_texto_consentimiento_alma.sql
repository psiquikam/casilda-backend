-- SOLO PARA QA. NO EJECUTAR EN PRODUCCIÓN. No forma parte de la secuencia de despliegue
-- (docs/DESPLIEGUE_BD_LINEA_ALMA.md).
--
-- Carga un texto de consentimiento de relleno para poder probar los flujos de Línea Alma mientras el
-- texto oficial pasa por revisión jurídica. El contenido NO tiene validez y no debe mostrarse a
-- personas usuarias reales.
--
-- Es idempotente. Cuando exista el texto oficial, cargarlo con su propio código y desactivar este:
--   UPDATE catalogoalmaitem SET activo = false
--   WHERE catalogo = 'textos-consentimiento' AND codigo = 'borrador-qa-v0';
INSERT INTO catalogoalmaitem (catalogo, codigo, etiqueta, activo)
VALUES ('textos-consentimiento', 'borrador-qa-v0',
        'BORRADOR QA, sin validez. Texto de relleno para pruebas: la persona autoriza el tratamiento de sus datos para la atención de Línea Alma. Pendiente del texto oficial aprobado por el área jurídica.',
        true)
ON CONFLICT (catalogo, codigo) DO UPDATE
SET etiqueta = EXCLUDED.etiqueta;
