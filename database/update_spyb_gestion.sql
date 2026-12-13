-- =====================================================================================================
-- Módulo Seguridad a Personas y Bienes (SPyB) — Gestión del analista (fase F4)
-- Contrato: «SPyB - Lo que necesitamos de Backend» (frontend, 7 de diciembre de 2026), sección 3 y Parte A §4-§5.
--
-- CUÁNDO EJECUTAR: después de desplegar el backend y de update_spyb_registros.sql. Hibernate agrega las columnas
-- nuevas de registroseguridad y crea observacionregistroseguridad y categoriavbgregistroseguridad. Idempotente.
--
-- MATRIZ DE PERMISOS
--   SPB_ANALISTA, SPB_COORDINACION, ADMIN: conteos, bandeja y sugerencias de casos (solo lectura).
--   SPB_ANALISTA, SPB_CENTRAL: observaciones (la Central solo en lo que registró; lo valida el servicio).
--   SPB_ANALISTA: vincular, declarar independiente, solicitar subsanación y crear caso (RF-SPB-039..042: la
--                 decisión la toma el analista).
-- =====================================================================================================

BEGIN;

SELECT pg_advisory_xact_lock(74839201);

INSERT INTO rol (id, codigo, nombre, activo)
SELECT (SELECT COALESCE(MAX(id), 0) FROM rol) + ROW_NUMBER() OVER (ORDER BY v.orden), v.codigo, v.nombre, true
FROM (VALUES
          (1, 'SPB_COORDINACION', 'Coordinación de Seguridad'),
          (2, 'SPB_ANALISTA', 'Analista de riesgos'),
          (3, 'SPB_CENTRAL', 'Central de monitoreo')
     ) AS v(orden, codigo, nombre)
WHERE NOT EXISTS (SELECT 1 FROM rol r WHERE r.codigo = v.codigo);

INSERT INTO endpoint (path, http_method, activo, publico) VALUES
    ('/seguridad/analista/conteos', 'GET', true, false),
    ('/seguridad/analista/bandeja', 'GET', true, false),
    ('/seguridad/casos/sugerencias-vinculacion', 'GET', true, false),
    ('/seguridad/registros/{id}/observaciones', 'POST', true, false),
    ('/seguridad/registros/{id}/vincular-caso', 'POST', true, false),
    ('/seguridad/registros/{id}/declarar-independiente', 'POST', true, false),
    ('/seguridad/registros/{id}/solicitar-subsanacion', 'POST', true, false),
    ('/seguridad/registros/{id}/crear-caso', 'POST', true, false)
ON CONFLICT (path, http_method) DO UPDATE SET activo = true, publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo IN ('SPB_ANALISTA', 'SPB_COORDINACION', 'ADMIN')
WHERE e.http_method = 'GET'
  AND e.path IN ('/seguridad/analista/conteos', '/seguridad/analista/bandeja', '/seguridad/casos/sugerencias-vinculacion')
ON CONFLICT (idendpoint, idrol) DO NOTHING;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo IN ('SPB_ANALISTA', 'SPB_CENTRAL')
WHERE e.path = '/seguridad/registros/{id}/observaciones' AND e.http_method = 'POST'
ON CONFLICT (idendpoint, idrol) DO NOTHING;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo = 'SPB_ANALISTA'
WHERE e.http_method = 'POST'
  AND e.path IN ('/seguridad/registros/{id}/vincular-caso', '/seguridad/registros/{id}/declarar-independiente',
                 '/seguridad/registros/{id}/solicitar-subsanacion', '/seguridad/registros/{id}/crear-caso')
ON CONFLICT (idendpoint, idrol) DO NOTHING;

COMMIT;
