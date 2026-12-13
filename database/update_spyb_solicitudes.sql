-- =====================================================================================================
-- Módulo Seguridad a Personas y Bienes (SPyB) — Solicitudes de acompañamiento (fase F3)
-- Contrato: «SPyB - Lo que necesitamos de Backend» (frontend, 7 de diciembre de 2026), Parte A §1-§2 y Parte B.
--
-- CUÁNDO EJECUTAR: después de desplegar el backend. Hibernate (ddl-auto: update) agrega las columnas nuevas de
-- solicitudatencion y remision y crea solicitudacompanamientoseguridad, remisionrelacionsituacion y
-- limiteconsultaseguridad. El script es idempotente.
--
-- QUÉ HACE
--   1. Vuelve opcional remision.idcargo (el vínculo o rol institucional lo reemplaza). Hibernate no quita un
--      NOT NULL existente; por eso va aquí.
--   2. Crea los roles SPyB si faltan (mismo bloque que update_spyb_registros.sql).
--   3. Permisos:
--        SPB_CENTRAL, SPB_ANALISTA, SPB_COORDINACION:
--          POST /solicitudes/acompanamiento, POST /solicitudes/acompanamiento/{id}/evidencias, GET /personas/**,
--          GET /seguridad/solicitudes-acompanamiento.
--        ADMIN: GET /seguridad/solicitudes-acompanamiento.
--        SPB_CENTRAL, SPB_ANALISTA: PATCH /seguridad/solicitudes-acompanamiento/{id}/asignacion.
--      Los roles SPyB NO reciben GET /solicitudes/** (Parte B §7: sin listados ni expedientes del Equipo de
--      Atención). Los demás roles adjuntan evidencias según database/update_permisos_evidencias_solicitud.sql;
--      quien no es ADMIN ni COORDINADOR solo adjunta a las solicitudes que radicó (exigirAccesoAdjuntar).
-- =====================================================================================================

BEGIN;

SELECT pg_advisory_xact_lock(74839201);

-- 1. Cargo del remitente opcional -------------------------------------------------------------------
ALTER TABLE remision ALTER COLUMN idcargo DROP NOT NULL;

-- 2. Roles ------------------------------------------------------------------------------------------
INSERT INTO rol (id, codigo, nombre, activo)
SELECT (SELECT COALESCE(MAX(id), 0) FROM rol) + ROW_NUMBER() OVER (ORDER BY v.orden), v.codigo, v.nombre, true
FROM (VALUES
          (1, 'SPB_COORDINACION', 'Coordinación de Seguridad'),
          (2, 'SPB_ANALISTA', 'Analista de riesgos'),
          (3, 'SPB_CENTRAL', 'Central de monitoreo')
     ) AS v(orden, codigo, nombre)
WHERE NOT EXISTS (SELECT 1 FROM rol r WHERE r.codigo = v.codigo);

-- 3. Rutas y permisos -------------------------------------------------------------------------------
INSERT INTO endpoint (path, http_method, activo, publico) VALUES
    ('/solicitudes/acompanamiento', 'POST', true, false),
    ('/solicitudes/acompanamiento/{id}/evidencias', 'POST', true, false),
    ('/personas/**', 'GET', true, false),
    ('/seguridad/solicitudes-acompanamiento', 'GET', true, false),
    ('/seguridad/solicitudes-acompanamiento/{id}/asignacion', 'PATCH', true, false)
ON CONFLICT (path, http_method) DO UPDATE SET activo = true, publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo IN ('SPB_CENTRAL', 'SPB_ANALISTA', 'SPB_COORDINACION')
WHERE (e.path, e.http_method) IN (
          ('/solicitudes/acompanamiento', 'POST'),
          ('/solicitudes/acompanamiento/{id}/evidencias', 'POST'),
          ('/personas/**', 'GET'),
          ('/seguridad/solicitudes-acompanamiento', 'GET'))
ON CONFLICT (idendpoint, idrol) DO NOTHING;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo = 'ADMIN'
WHERE e.path = '/seguridad/solicitudes-acompanamiento' AND e.http_method = 'GET'
ON CONFLICT (idendpoint, idrol) DO NOTHING;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo IN ('SPB_CENTRAL', 'SPB_ANALISTA')
WHERE e.path = '/seguridad/solicitudes-acompanamiento/{id}/asignacion' AND e.http_method = 'PATCH'
ON CONFLICT (idendpoint, idrol) DO NOTHING;

COMMIT;
