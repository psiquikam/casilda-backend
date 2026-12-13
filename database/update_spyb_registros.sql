-- =====================================================================================================
-- Módulo Seguridad a Personas y Bienes (SPyB) — Base y registros (fases F1 y F2)
-- Contrato: «SPyB - Lo que necesitamos de Backend» (frontend, 7 de diciembre de 2026), secciones 3 y Parte A §3.
--
-- CUÁNDO EJECUTAR: después de desplegar el backend con estas entidades. Las tablas (registroseguridad,
-- personaregistroseguridad, evidenciaregistroseguridad, tipoevidenciaregistroseguridad, eventoseguridad y
-- consecutivoseguridad) las crea Hibernate (ddl-auto: update). El script es idempotente.
--
-- QUÉ HACE
--   1. Crea los roles SPB_ANALISTA, SPB_COORDINACION y SPB_CENTRAL si no existen (MAX(id)+1 bajo el advisory
--      lock de docs/GUIA_CREACION_ROLES.md). No se crea SPB_VIGILANTE: la vigilancia entrará sin cuenta.
--   2. Registra las rutas /seguridad/registros/** y sus permisos.
--   3. Da lectura de maestros (/maestros/**) a SPB_CENTRAL, como ya la tienen SPB_ANALISTA y SPB_COORDINACION.
--
-- QUÉ NO HACE: no asigna roles a usuarios (usuariorol, según la guía).
--
-- MATRIZ DE PERMISOS
--   SPB_CENTRAL, SPB_ANALISTA, SPB_COORDINACION, ADMIN: todas las rutas de abajo.
--   La visibilidad fina la valida RegistroSeguridadService: la Central solo ve lo que registró y solo quien
--   registró puede adjuntar archivos.
-- =====================================================================================================

BEGIN;

SELECT pg_advisory_xact_lock(74839201);

-- 1. Roles ------------------------------------------------------------------------------------------
INSERT INTO rol (id, codigo, nombre, activo)
SELECT (SELECT COALESCE(MAX(id), 0) FROM rol) + ROW_NUMBER() OVER (ORDER BY v.orden), v.codigo, v.nombre, true
FROM (VALUES
          (1, 'SPB_COORDINACION', 'Coordinación de Seguridad'),
          (2, 'SPB_ANALISTA', 'Analista de riesgos'),
          (3, 'SPB_CENTRAL', 'Central de monitoreo')
     ) AS v(orden, codigo, nombre)
WHERE NOT EXISTS (SELECT 1 FROM rol r WHERE r.codigo = v.codigo);

UPDATE rol SET activo = true WHERE codigo IN ('SPB_COORDINACION', 'SPB_ANALISTA', 'SPB_CENTRAL');

-- 2. Rutas ------------------------------------------------------------------------------------------
INSERT INTO endpoint (path, http_method, activo, publico) VALUES
    ('/seguridad/registros', 'POST', true, false),
    ('/seguridad/registros', 'GET', true, false),
    ('/seguridad/registros/{id}', 'GET', true, false),
    ('/seguridad/registros/{id}/evidencias', 'POST', true, false),
    ('/seguridad/registros/{id}/evidencias/{idEvidencia}', 'GET', true, false)
ON CONFLICT (path, http_method) DO UPDATE SET activo = true, publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo IN ('SPB_CENTRAL', 'SPB_ANALISTA', 'SPB_COORDINACION', 'ADMIN')
WHERE (e.path, e.http_method) IN (
          ('/seguridad/registros', 'POST'),
          ('/seguridad/registros', 'GET'),
          ('/seguridad/registros/{id}', 'GET'),
          ('/seguridad/registros/{id}/evidencias', 'POST'),
          ('/seguridad/registros/{id}/evidencias/{idEvidencia}', 'GET'))
ON CONFLICT (idendpoint, idrol) DO NOTHING;

-- 3. Maestros para la Central -----------------------------------------------------------------------
INSERT INTO endpoint (path, http_method, activo, publico) VALUES ('/maestros/**', 'GET', true, false)
ON CONFLICT (path, http_method) DO NOTHING;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo IN ('SPB_CENTRAL', 'SPB_ANALISTA', 'SPB_COORDINACION')
WHERE e.path = '/maestros/**' AND e.http_method = 'GET'
ON CONFLICT (idendpoint, idrol) DO NOTHING;

COMMIT;
