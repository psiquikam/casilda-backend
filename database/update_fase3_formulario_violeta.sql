-- Fase 3 de Línea Alma: Formulario Violeta, contacto efectivo, controles y remisiones con origen.
--
-- Qué hace:
--   1. Agrega «grupo» y «padre» a los ítems de catálogo.
--   2. Agrega a las remisiones quién las abrió (autor, perfil de origen, número de control) y, a las
--      rutas externas, el nombre de la entidad cuando es «Otra». Calcula el perfil de las anteriores.
--   3. Agrega a los seguimientos del caso el registro del Formulario Violeta de cada control.
--   4. Crea la tabla de diagnósticos CIE-10.
--   5. Pasa el presunto agresor de los primeros contactos ya guardados a cuatro campos de nombre.
--   6. Carga catálogos PROVISIONALES (ver la nota) y un subconjunto PROVISIONAL de diagnósticos.
--   7. Registra las rutas nuevas y sus permisos.
--
-- PROVISIONAL (preguntas P-06 a P-09 de producto, todavía abiertas): los catálogos del paso 6 son los
-- del prototipo del frontend (casilda-frontend: linea-alma/mocks/violeta-mock-seed.ts). Los que dicen
-- «de demostración» (EPS, sedes, unidades académicas, programas) y la lista corta de departamentos y
-- municipios NO son datos oficiales: sirven para probar y deben reemplazarse antes de encender en
-- producción las banderas caracterizacionAmpliada, violencias y evaluacion. Para reemplazar un
-- catálogo: desactivar sus ítems provisionales (activo = false) e insertar los oficiales; no borrar
-- códigos ya usados en registros.
--
-- CIE-10: el paso 6 carga solo 8 diagnósticos de prueba. El catálogo oficial vigente (Ministerio de
-- Salud) se carga aparte en la tabla diagnosticoalma (codigo, nombre, activo), por ejemplo con
--   \copy diagnosticoalma (codigo, nombre, activo) FROM 'cie10.csv' WITH (FORMAT csv, HEADER true)
-- usando el código sin punto (F320, no F32.0). Este script no inventa ese catálogo.
--
-- Requiere: update_ciclo_caso_psicologia.sql (seguimientos) y update_roles_catalogo_linea_alma.sql.
-- Las tablas catalogoalmaitem, rutaexternaalma y derivacioninternaalma deben existir.
-- Es idempotente. Ejecutar en una sola transacción:
--   psql -1 -v ON_ERROR_STOP=1 -f update_fase3_formulario_violeta.sql

-- 1. Catálogos con agrupación y dependencia.
ALTER TABLE catalogoalmaitem ADD COLUMN IF NOT EXISTS grupo VARCHAR(80);
ALTER TABLE catalogoalmaitem ADD COLUMN IF NOT EXISTS padre VARCHAR(80);

-- 2. Origen de las remisiones.
ALTER TABLE rutaexternaalma ADD COLUMN IF NOT EXISTS entidadotra VARCHAR(100);
ALTER TABLE rutaexternaalma ADD COLUMN IF NOT EXISTS idusuarioautor BIGINT REFERENCES usuario(id);
ALTER TABLE rutaexternaalma ADD COLUMN IF NOT EXISTS perfilorigen VARCHAR(20);
ALTER TABLE rutaexternaalma ADD COLUMN IF NOT EXISTS numerocontrol INTEGER;
ALTER TABLE derivacioninternaalma ADD COLUMN IF NOT EXISTS idusuarioautor BIGINT REFERENCES usuario(id);
ALTER TABLE derivacioninternaalma ADD COLUMN IF NOT EXISTS perfilorigen VARCHAR(20);
ALTER TABLE derivacioninternaalma ADD COLUMN IF NOT EXISTS numerocontrol INTEGER;

-- Remisiones anteriores: el autor sale de la auditoría de la fila (correo de quien la creó). El perfil
-- es PSICOLOGIA si la remisión es de un caso o si su autora tiene el rol ALMA_PSICOLOGIA; APH en otro caso.
-- El número de control de las anteriores queda vacío: no se puede reconstruir.
UPDATE rutaexternaalma r
SET idusuarioautor = u.id
FROM usuario u
WHERE r.idusuarioautor IS NULL AND lower(u.email) = lower(r.created_by);

UPDATE derivacioninternaalma d
SET idusuarioautor = u.id
FROM usuario u
WHERE d.idusuarioautor IS NULL AND lower(u.email) = lower(d.created_by);

UPDATE rutaexternaalma r
SET perfilorigen = CASE
        WHEN r.idatencion IS NULL THEN 'PSICOLOGIA'
        WHEN EXISTS (SELECT 1 FROM usuariorol ur JOIN rol ro ON ro.id = ur.idrol
                     WHERE ur.idusuario = r.idusuarioautor AND ro.codigo = 'ALMA_PSICOLOGIA') THEN 'PSICOLOGIA'
        ELSE 'APH' END
WHERE r.perfilorigen IS NULL;

UPDATE derivacioninternaalma d
SET perfilorigen = CASE
        WHEN d.idatencion IS NULL THEN 'PSICOLOGIA'
        WHEN EXISTS (SELECT 1 FROM usuariorol ur JOIN rol ro ON ro.id = ur.idrol
                     WHERE ur.idusuario = d.idusuarioautor AND ro.codigo = 'ALMA_PSICOLOGIA') THEN 'PSICOLOGIA'
        ELSE 'APH' END
WHERE d.perfilorigen IS NULL;

-- 3. Registro del Formulario Violeta en cada control.
ALTER TABLE seguimientocasopsicologia ADD COLUMN IF NOT EXISTS registro JSONB;

-- 4. Diagnósticos CIE-10.
CREATE TABLE IF NOT EXISTS diagnosticoalma (
    codigo VARCHAR(10) PRIMARY KEY,
    nombre VARCHAR(300) NOT NULL,
    activo BOOLEAN NOT NULL
);

-- 5. Presunto agresor en cuatro campos de nombre. Regla acordada con el frontend: la primera palabra
-- queda como primer nombre (o primer apellido) y el resto como segundo. Solo toca los registros que
-- todavía traen «nombres» o «apellidos»; repetirlo no cambia nada.
UPDATE primercontactopsicologia pc
SET datos = jsonb_set(pc.datos, '{presuntoAgresor}',
        ((pc.datos->'presuntoAgresor') - 'nombres' - 'apellidos')
        || jsonb_strip_nulls(jsonb_build_object(
            'primerNombre', NULLIF(split_part(p.nombres, ' ', 1), ''),
            'segundoNombre', NULLIF(btrim(substr(p.nombres, length(split_part(p.nombres, ' ', 1)) + 1)), ''),
            'primerApellido', NULLIF(split_part(p.apellidos, ' ', 1), ''),
            'segundoApellido', NULLIF(btrim(substr(p.apellidos, length(split_part(p.apellidos, ' ', 1)) + 1)), ''))))
FROM (
    SELECT id,
           btrim(coalesce(datos->'presuntoAgresor'->>'nombres', '')) AS nombres,
           btrim(coalesce(datos->'presuntoAgresor'->>'apellidos', '')) AS apellidos
    FROM primercontactopsicologia
    WHERE jsonb_typeof(datos->'presuntoAgresor') = 'object'
      AND (datos->'presuntoAgresor' ? 'nombres' OR datos->'presuntoAgresor' ? 'apellidos')
) p
WHERE pc.id = p.id;

-- 6. Catálogos PROVISIONALES. No sobrescribe etiquetas ni desactivaciones hechas después.
INSERT INTO catalogoalmaitem (catalogo, codigo, etiqueta, activo, grupo, padre) VALUES
    -- Especialistas por convenio con Bienestar: cada uno se registra como una derivación interna.
    ('destinos-internos', 'PSICOORIENTACION_PRESENCIAL', 'Psicoorientación presencial', true, 'CONVENIO_BIENESTAR', NULL),
    ('destinos-internos', 'PSICOORIENTACION_LINEA_BIENESTAR', 'Psicoorientación Línea Bienestar Universitario', true, 'CONVENIO_BIENESTAR', NULL),
    ('destinos-internos', 'TELEPSIQUIATRIA', 'Telepsiquiatría', true, 'CONVENIO_BIENESTAR', NULL),
    ('destinos-internos', 'REMISION_HAMA', 'Remisión HAMA', true, 'CONVENIO_BIENESTAR', NULL),
    ('destinos-internos', 'CARTA_DEL_MILLON', 'Carta del millón', true, 'CONVENIO_BIENESTAR', NULL),

    ('sexos', 'MUJER', 'Mujer', true, NULL, NULL),
    ('sexos', 'HOMBRE', 'Hombre', true, NULL, NULL),
    ('sexos', 'INTERSEXUAL', 'Intersexual', true, NULL, NULL),
    ('sexos', 'NO_INFORMA', 'Prefiere no informar', true, NULL, NULL),

    ('orientaciones-sexuales', 'HETEROSEXUAL', 'Heterosexual', true, NULL, NULL),
    ('orientaciones-sexuales', 'LESBIANA', 'Lesbiana', true, NULL, NULL),
    ('orientaciones-sexuales', 'GAY', 'Gay', true, NULL, NULL),
    ('orientaciones-sexuales', 'BISEXUAL', 'Bisexual', true, NULL, NULL),
    ('orientaciones-sexuales', 'PANSEXUAL', 'Pansexual', true, NULL, NULL),
    ('orientaciones-sexuales', 'ASEXUAL', 'Asexual', true, NULL, NULL),
    ('orientaciones-sexuales', 'OTRA', 'Otra', true, NULL, NULL),
    ('orientaciones-sexuales', 'NO_INFORMA', 'Prefiere no informar', true, NULL, NULL),

    ('estados-civiles', 'SOLTERO', 'Soltero/a', true, NULL, NULL),
    ('estados-civiles', 'CASADO', 'Casado/a', true, NULL, NULL),
    ('estados-civiles', 'UNION_LIBRE', 'Unión libre', true, NULL, NULL),
    ('estados-civiles', 'SEPARADO', 'Separado/a o divorciado/a', true, NULL, NULL),
    ('estados-civiles', 'VIUDO', 'Viudo/a', true, NULL, NULL),
    ('estados-civiles', 'NO_INFORMA', 'No informa', true, NULL, NULL),

    ('escolaridades', 'PRIMARIA', 'Primaria', true, NULL, NULL),
    ('escolaridades', 'SECUNDARIA', 'Secundaria', true, NULL, NULL),
    ('escolaridades', 'TECNICA', 'Técnica', true, NULL, NULL),
    ('escolaridades', 'TECNOLOGICA', 'Tecnológica', true, NULL, NULL),
    ('escolaridades', 'PREGRADO', 'Pregrado', true, NULL, NULL),
    ('escolaridades', 'POSGRADO', 'Posgrado', true, NULL, NULL),
    ('escolaridades', 'NINGUNA', 'Ninguna', true, NULL, NULL),
    ('escolaridades', 'NO_INFORMA', 'No informa', true, NULL, NULL),

    ('regimenes-salud', 'CONTRIBUTIVO', 'Contributivo', true, NULL, NULL),
    ('regimenes-salud', 'SUBSIDIADO', 'Subsidiado', true, NULL, NULL),
    ('regimenes-salud', 'ESPECIAL', 'Especial o de excepción', true, NULL, NULL),
    ('regimenes-salud', 'NO_AFILIADO', 'No afiliado', true, NULL, NULL),
    ('regimenes-salud', 'NO_INFORMA', 'No informa', true, NULL, NULL),

    -- De demostración: reemplazar por las EPS oficiales.
    ('eps', 'EPS_DEMO_1', 'EPS de demostración 1', true, NULL, NULL),
    ('eps', 'EPS_DEMO_2', 'EPS de demostración 2', true, NULL, NULL),
    ('eps', 'EPS_DEMO_3', 'EPS de demostración 3', true, NULL, NULL),
    ('eps', 'OTRA', 'Otra', true, NULL, NULL),
    ('eps', 'NINGUNA', 'Ninguna', true, NULL, NULL),

    -- Lista corta de prueba (códigos DANE): cargar la división político-administrativa completa.
    ('departamentos', '05', 'Antioquia', true, NULL, NULL),
    ('departamentos', '11', 'Bogotá, D. C.', true, NULL, NULL),
    ('departamentos', '17', 'Caldas', true, NULL, NULL),
    ('municipios', '05001', 'Medellín', true, NULL, '05'),
    ('municipios', '05088', 'Bello', true, NULL, '05'),
    ('municipios', '05266', 'Envigado', true, NULL, '05'),
    ('municipios', '05360', 'Itagüí', true, NULL, '05'),
    ('municipios', '05615', 'Rionegro', true, NULL, '05'),
    ('municipios', '11001', 'Bogotá, D. C.', true, NULL, '11'),
    ('municipios', '17001', 'Manizales', true, NULL, '17'),

    -- De demostración: reemplazar por sedes, unidades académicas y programas oficiales.
    ('sedes', 'CIUDAD_UNIVERSITARIA', 'Ciudad Universitaria', true, NULL, NULL),
    ('sedes', 'SEDE_DEMO_REGIONAL', 'Sede regional de demostración', true, NULL, NULL),
    ('sedes', 'OTRA', 'Otra sede o seccional', true, NULL, NULL),
    ('unidades-academicas', 'UA_DEMO_1', 'Unidad académica de demostración 1', true, NULL, NULL),
    ('unidades-academicas', 'UA_DEMO_2', 'Unidad académica de demostración 2', true, NULL, NULL),
    ('programas', 'PRG_DEMO_11', 'Programa de demostración 1.1', true, NULL, 'UA_DEMO_1'),
    ('programas', 'PRG_DEMO_12', 'Programa de demostración 1.2', true, NULL, 'UA_DEMO_1'),
    ('programas', 'PRG_DEMO_21', 'Programa de demostración 2.1', true, NULL, 'UA_DEMO_2'),

    ('discapacidades', 'SIN_DISCAPACIDAD', 'No tiene discapacidad', true, NULL, NULL),
    ('discapacidades', 'CIEGA', 'Persona ciega', true, NULL, NULL),
    ('discapacidades', 'BAJA_VISION', 'Persona con baja visión', true, NULL, NULL),
    ('discapacidades', 'SORDO_ORALIZADO', 'Persona sordo-oralizado', true, NULL, NULL),
    ('discapacidades', 'HIPOACUSIA', 'Persona con hipoacusia', true, NULL, NULL),
    ('discapacidades', 'MIEMBROS_SUPERIORES', 'Persona con compromiso en miembros superiores', true, NULL, NULL),
    ('discapacidades', 'MIEMBROS_INFERIORES', 'Persona con compromiso en miembros inferiores', true, NULL, NULL),
    ('discapacidades', 'MIEMBROS_SUPERIORES_INFERIORES', 'Persona con compromiso en miembros superiores e inferiores', true, NULL, NULL),
    ('discapacidades', 'INTELECTUAL', 'Discapacidad intelectual', true, NULL, NULL),
    ('discapacidades', 'PSICOSOCIAL', 'Discapacidad psicosocial', true, NULL, NULL),
    ('discapacidades', 'MULTIPLE', 'Discapacidad múltiple', true, NULL, NULL),
    ('discapacidades', 'TALLA_BAJA', 'Talla baja', true, NULL, NULL),
    ('discapacidades', 'SORDOCEGUERA', 'Sordoceguera', true, NULL, NULL),
    ('discapacidades', 'SORDOSENANTE', 'Persona sordoseñante', true, NULL, NULL),
    ('discapacidades', 'OTRA', 'Otra ¿cuál?', true, NULL, NULL),

    ('tipos-violencia', 'PSICOLOGICA', 'Violencia psicológica', true, NULL, NULL),
    ('tipos-violencia', 'SEXUAL', 'Violencia sexual', true, NULL, NULL),
    ('tipos-violencia', 'FISICA', 'Violencia física', true, NULL, NULL),
    ('tipos-violencia', 'ECONOMICA_PATRIMONIAL', 'Violencia económica o patrimonial', true, NULL, NULL),
    ('tipos-violencia', 'POR_PREJUICIO', 'Violencia por prejuicio', true, NULL, NULL),
    ('tipos-violencia', 'INSTITUCIONAL', 'Violencia institucional', true, NULL, NULL),

    -- Solo la violencia psicológica tiene subtipos definidos; faltan los de los otros cinco tipos.
    ('subtipos-violencia', 'CONSTRENIMIENTO_ILEGAL', 'Constreñimiento ilegal', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'LENGUAJE_MISOGINO_SEXISTA_ODIO', 'Lenguaje misógino, sexista o discursos de odio', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'ABUSO_PODER_CONFIANZA', 'Abuso de poder y/o confianza', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'ACCION_DEGRADANTE', 'Acción que degrade a la otra persona', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'OMISION_DEGRADANTE', 'Omisión que degrade a la otra persona', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'ACCION_CONTROL', 'Acción que busque controlar los comportamientos, creencias o decisiones de otra persona', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'OMISION_CONTROL', 'Omisión que busque controlar los comportamientos, creencias o decisiones de otra persona', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'INTIMIDACION', 'Intimidación', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'MANIPULACION', 'Manipulación', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'AMENAZA_DIRECTA', 'Amenaza directa', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'AMENAZA_INDIRECTA', 'Amenaza indirecta', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'HUMILLACION', 'Humillación', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'AISLAMIENTO', 'Aislamiento', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'INJURIA', 'Injuria', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'CALUMNIA', 'Calumnia', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'INJURIA_VIA_DE_HECHO', 'Injuria por vía de hecho', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'VIOLENCIA_EPISTEMICA', 'Violencia epistémica', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'TEC_INFORMACION_PRIVADA', 'Acceso, uso, control, manipulación, intercambio o publicación no autorizada de información privada y datos personales', true, 'NUEVAS_TECNOLOGIAS', 'PSICOLOGICA'),
    ('subtipos-violencia', 'TEC_SUPLANTACION_IDENTIDAD', 'Suplantación y robo de identidad', true, 'NUEVAS_TECNOLOGIAS', 'PSICOLOGICA'),
    ('subtipos-violencia', 'TEC_VIGILANCIA_MONITOREO', 'Actos de vigilancia y monitoreo', true, 'NUEVAS_TECNOLOGIAS', 'PSICOLOGICA'),
    ('subtipos-violencia', 'TEC_CIBERHOSTIGAMIENTO', 'Ciberhostigamiento o ciberacecho', true, 'NUEVAS_TECNOLOGIAS', 'PSICOLOGICA'),
    ('subtipos-violencia', 'TEC_CIBERACOSO', 'Ciberacoso', true, 'NUEVAS_TECNOLOGIAS', 'PSICOLOGICA'),
    ('subtipos-violencia', 'TEC_CIBERBULLYING', 'Ciberbullying', true, 'NUEVAS_TECNOLOGIAS', 'PSICOLOGICA'),
    ('subtipos-violencia', 'TEC_SLUTSHAMING', 'Slutshaming', true, 'NUEVAS_TECNOLOGIAS', 'PSICOLOGICA'),
    ('subtipos-violencia', 'TEC_ATAQUES_GRUPOS_MUJERES', 'Ataques a grupos, organizaciones o comunidades de mujeres', true, 'NUEVAS_TECNOLOGIAS', 'PSICOLOGICA'),
    ('subtipos-violencia', 'OTRA_CONDUCTA', 'Otra conducta que implique un perjuicio a la salud psicológica, autodeterminación o al desarrollo personal', true, NULL, 'PSICOLOGICA'),
    ('subtipos-violencia', 'NO_APLICA', 'No aplica', true, NULL, 'PSICOLOGICA'),

    ('ambitos-hecho', 'PRESENCIAL', 'Presencial', true, NULL, NULL),
    ('ambitos-hecho', 'VIRTUAL', 'Virtual', true, NULL, NULL),
    ('ambitos-hecho', 'MIXTO', 'Presencial y virtual', true, NULL, NULL),
    ('lugares-ocurrencia', 'DENTRO_UDEA', 'Dentro de la UdeA', true, NULL, NULL),
    ('lugares-ocurrencia', 'FUERA_UDEA', 'Fuera de la UdeA', true, NULL, NULL),
    ('lugares-ocurrencia', 'ENTORNO_VIRTUAL', 'Entorno virtual', true, NULL, NULL),
    ('actividades-misionales', 'DOCENCIA', 'Docencia', true, NULL, NULL),
    ('actividades-misionales', 'INVESTIGACION', 'Investigación', true, NULL, NULL),
    ('actividades-misionales', 'EXTENSION', 'Extensión', true, NULL, NULL),

    ('vinculos-agresor-udea', 'CONTRATISTA_CIS', 'Contratista CIS', true, NULL, NULL),
    ('vinculos-agresor-udea', 'CONTRATISTA_FUNDACION_UDEA', 'Contratista Fundación UdeA', true, NULL, NULL),
    ('vinculos-agresor-udea', 'DOCENTE', 'Docente', true, NULL, NULL),
    ('vinculos-agresor-udea', 'EGRESADO', 'Egresado', true, NULL, NULL),
    ('vinculos-agresor-udea', 'EMPLEADO_ADMINISTRATIVO', 'Empleado administrativo', true, NULL, NULL),
    ('vinculos-agresor-udea', 'ESTUDIANTE', 'Estudiante', true, NULL, NULL),
    ('vinculos-agresor-udea', 'EXTERNO', 'Externo', true, NULL, NULL),
    ('vinculos-agresor-udea', 'JUBILADO', 'Jubilado', true, NULL, NULL),
    ('vinculos-agresor-udea', 'PENSIONADO', 'Pensionado', true, NULL, NULL),
    ('vinculos-agresor-udea', 'PERSONAL_NO_DOCENTE', 'Personal no docente', true, NULL, NULL),
    ('vinculos-agresor-udea', 'PRESTADOR_SERVICIOS', 'Prestador de servicios', true, NULL, NULL),
    ('vinculos-agresor-udea', 'OTRO', 'Otro', true, NULL, NULL),
    ('vinculos-agresor-udea', 'NO_SABE', 'No sabe', true, NULL, NULL),
    ('vinculos-agresor-udea', 'SIN_VINCULO', 'No tiene vínculo con la universidad', true, NULL, NULL),

    ('tipos-diagnostico', 'EN_ESTUDIO', 'En estudio', true, NULL, NULL),
    ('tipos-diagnostico', 'CONFIRMADO', 'Confirmado', true, NULL, NULL)
ON CONFLICT (catalogo, codigo) DO NOTHING;

-- Diagnósticos de prueba (PROVISIONAL): ocho códigos para poder probar la evaluación.
INSERT INTO diagnosticoalma (codigo, nombre, activo) VALUES
    ('Z000', 'Examen médico general', true),
    ('Z630', 'Problemas en la relación entre esposos o pareja', true),
    ('Z637', 'Problemas relacionados con otros hechos estresantes que afectan a la familia y al hogar', true),
    ('Z658', 'Otros problemas especificados relacionados con circunstancias psicosociales', true),
    ('Z733', 'Problemas relacionados con el estrés, no clasificados en otra parte', true),
    ('F320', 'Episodio depresivo leve', true),
    ('F411', 'Trastorno de ansiedad generalizada', true),
    ('F432', 'Trastornos de adaptación', true)
ON CONFLICT (codigo) DO NOTHING;

-- 7. Rutas nuevas y permisos. Opera ALMA_PSICOLOGIA y ADMIN; ALMA_COORDINACION y REVISOR solo leen.
DROP TABLE IF EXISTS matriz_permisos_fase3_alma;
CREATE TEMPORARY TABLE matriz_permisos_fase3_alma (
    path VARCHAR(255) NOT NULL,
    http_method VARCHAR(10) NOT NULL,
    codigo_rol VARCHAR(50) NOT NULL
);

INSERT INTO matriz_permisos_fase3_alma (path, http_method, codigo_rol) VALUES
    ('/alma/diagnosticos', 'GET', 'ADMIN'),
    ('/alma/diagnosticos', 'GET', 'ALMA_PSICOLOGIA'),
    ('/alma/diagnosticos', 'GET', 'ALMA_COORDINACION'),
    ('/alma/diagnosticos', 'GET', 'REVISOR'),
    ('/alma/psicologia/novedades/{idAtencion}/iniciar-atencion', 'POST', 'ADMIN'),
    ('/alma/psicologia/novedades/{idAtencion}/iniciar-atencion', 'POST', 'ALMA_PSICOLOGIA'),
    ('/alma/psicologia/novedades/{idAtencion}/reserva-caso', 'POST', 'ADMIN'),
    ('/alma/psicologia/novedades/{idAtencion}/reserva-caso', 'POST', 'ALMA_PSICOLOGIA'),
    ('/alma/casos/{numeroCaso}/control/tomar', 'POST', 'ADMIN'),
    ('/alma/casos/{numeroCaso}/control/tomar', 'POST', 'ALMA_PSICOLOGIA');

SELECT setval(
    pg_get_serial_sequence('endpoint', 'id'),
    GREATEST(COALESCE((SELECT MAX(id) FROM endpoint), 1),
             nextval(pg_get_serial_sequence('endpoint', 'id'))),
    true
);

INSERT INTO endpoint (path, http_method, activo, publico)
SELECT DISTINCT m.path, m.http_method, true, false
FROM matriz_permisos_fase3_alma m
ON CONFLICT (path, http_method) DO UPDATE
SET activo = true,
    publico = false;

-- La matriz manda: se quitan los permisos anteriores de estas rutas y se dejan solo los de la tabla.
DELETE FROM endpointrole er
USING endpoint e
WHERE er.idendpoint = e.id
  AND EXISTS (
      SELECT 1 FROM matriz_permisos_fase3_alma m
      WHERE m.path = e.path AND m.http_method = e.http_method
  );

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM matriz_permisos_fase3_alma m
JOIN endpoint e ON e.path = m.path AND e.http_method = m.http_method
JOIN rol r ON r.codigo = m.codigo_rol
ON CONFLICT (idendpoint, idrol) DO NOTHING;

DROP TABLE matriz_permisos_fase3_alma;
