-- Ejecutar despues de insert_catalogos_aph.sql, hotfix_catalogos_linea_alma.sql
-- y update_rutas_linea_123_alma.sql. Los codigos anteriores se conservan inactivos.
BEGIN;

ALTER TABLE derivacioninternaalma ALTER COLUMN motivo DROP NOT NULL;
ALTER TABLE rutaexternaalma ALTER COLUMN motivo DROP NOT NULL;

INSERT INTO catalogoalmaitem (catalogo, codigo, etiqueta, activo) VALUES
    ('parentescos-solicitante', 'COMPANERIA_ESTUDIO', 'Compañera / Compañero de estudio', true),
    ('parentescos-solicitante', 'PERSONAL_ADMINISTRATIVO', 'Personal administrativo de la Universidad', true),
    ('parentescos-solicitante', 'VECINDAD', 'Vecina / Vecino', true),
    ('parentescos-solicitante', 'CONOCIDA', 'Persona conocida (otro vínculo)', true),
    ('parentescos-solicitante', 'SIN_VINCULO', 'Sin vínculo previo', true),
    ('destinos-internos', 'SIN_DECISION', 'No acepta / No toma ninguna decisión en esta sesión', true),
    ('destinos-internos', 'PSICOORIENTACION_GENERO', 'Psicoorientación con perspectiva de género', true),
    ('rutas-externas', 'SIN_DECISION', 'No acepta / No toma ninguna decisión en esta sesión', true),
    ('rutas-externas', 'DUPLA_PSICOJURIDICA', 'Dupla Psico jurídica - Secretaría Mujeres Medellín', true),
    ('rutas-externas', 'GERENCIA_DIVERSIDADES', 'Gerencia de Diversidades Sexuales e Identidades de Género - Medellín', true),
    ('rutas-externas', 'LINEA_122', 'Línea 122 - Fiscalía', true),
    ('rutas-externas', 'LINEA_155', 'Línea 155 - Nacional', true),
    ('destinos-internos-aph', 'SPYB', 'Seguridad a personas y bienes', true),
    ('destinos-internos-aph', 'MASCULINIDADES', 'Programa de masculinidades', true),
    ('destinos-internos-aph', 'BIENESTAR_FACULTAD', 'Bienestar universitario de la facultad, escuela o instituto correspondiente', true),
    ('identidades-genero', 'MUJER_CIS', 'Mujer cisgénero', true),
    ('identidades-genero', 'HOMBRE_CIS', 'Hombre cisgénero', true),
    ('identidades-genero', 'MUJER_TRANS', 'Mujer trans', true),
    ('identidades-genero', 'HOMBRE_TRANS', 'Hombre trans', true),
    ('identidades-genero', 'NO_BINARIA', 'Persona no binaria', true),
    ('identidades-genero', 'OTRA', 'Otra', true),
    ('identidades-genero', 'NO_INFORMA', 'Prefiere no informar', true),
    ('vinculos-udea', 'CONTRATISTA_CIS', 'Contratista CIS', true),
    ('vinculos-udea', 'CONTRATISTA', 'Contratista', true),
    ('vinculos-udea', 'DOCENTE_VINCULADO', 'Docente vinculado', true),
    ('vinculos-udea', 'DOCENTE_OCASIONAL', 'Docente ocasional', true),
    ('vinculos-udea', 'DOCENTE_CATEDRA', 'Docente cátedra', true),
    ('vinculos-udea', 'DOCENTE_CATEDRA_50', 'Docente cátedra 50', true),
    ('vinculos-udea', 'EGRESADO', 'Egresado', true),
    ('vinculos-udea', 'EMPLEADO_ADMINISTRATIVO', 'Empleado administrativo', true),
    ('vinculos-udea', 'ESTUDIANTE_PREGRADO', 'Estudiante de pregrado', true),
    ('vinculos-udea', 'ESTUDIANTE_POSGRADO', 'Estudiante de posgrado', true),
    ('vinculos-udea', 'ESTUDIANTE_TECNOLOGIA', 'Estudiante de tecnología', true),
    ('vinculos-udea', 'EXTERNO', 'Externo', true),
    ('vinculos-udea', 'JUBILADO', 'Jubilado', true),
    ('vinculos-udea', 'PENSIONADO', 'Pensionado', true),
    ('vinculos-udea', 'PERSONAL_NO_DOCENTE', 'Personal no docente', true),
    ('vinculos-udea', 'PRESTADOR_SERVICIOS', 'Prestador de servicios', true),
    ('vinculos-udea', 'OTRO', 'Otro', true),
    ('vinculos-udea', 'SIN_VINCULO', 'No tiene vínculo con la universidad', true)
ON CONFLICT (catalogo, codigo) DO UPDATE
SET etiqueta = EXCLUDED.etiqueta, activo = true;

UPDATE catalogoalmaitem SET activo = false
WHERE (catalogo = 'parentescos-solicitante' AND codigo IN
       ('COMPANERIA_ACADEMICA', 'PERSONAL_ADMINISTRATIVO_UDEA', 'VECINA_VECINO',
        'CONOCIDA_OTRO_VINCULO', 'SIN_VINCULO_PREVIO'))
   OR (catalogo = 'destinos-internos' AND codigo IN ('NO_ACEPTA_NO_DECIDE', 'BIENESTAR_FACULTAD'))
   OR (catalogo = 'rutas-externas' AND codigo IN
       ('NO_ACEPTA_NO_DECIDE', 'DUPLA_PSICOJURIDICA_SECRETARIA_MUJERES_MEDELLIN',
        'GERENCIA_DIVERSIDADES_MEDELLIN', 'LINEA_122_FISCALIA', 'LINEA_155_NACIONAL', 'LINEA_123'));

COMMIT;
