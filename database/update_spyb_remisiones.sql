-- =====================================================================================================
-- Módulo Seguridad a Personas y Bienes (SPyB) — Remisiones y requerimientos de la UAD
-- Identificador para controlmigracion: 20261216_04_spyb_remisiones
--
-- CUÁNDO EJECUTAR: después de desplegar el backend (Hibernate crea remisionseguridad y
-- requerimientouadseguridad) y de update_spyb_gestion.sql y update_roles_catalogo_linea_alma.sql.
-- Se puede repetir sin efecto.
-- =====================================================================================================

BEGIN;

SELECT pg_advisory_xact_lock(74839201);

-- El historial gana dos acciones y ddl-auto no actualiza la restricción CHECK del enum.
ALTER TABLE eventoseguridad DROP CONSTRAINT IF EXISTS eventoseguridad_accion_check;

SELECT setval(
    pg_get_serial_sequence('endpoint', 'id'),
    GREATEST(COALESCE((SELECT MAX(id) FROM endpoint), 1),
             nextval(pg_get_serial_sequence('endpoint', 'id'))),
    true
);

INSERT INTO endpoint (path, http_method, activo, publico) VALUES
    ('/seguridad/remisiones', 'POST', true, false),
    ('/seguridad/remisiones', 'GET', true, false),
    ('/seguridad/remisiones-recibidas', 'GET', true, false),
    ('/seguridad/remisiones/{id}/uad-consecutivo', 'PATCH', true, false),
    ('/seguridad/remisiones/{id}/uad-radicado', 'PATCH', true, false),
    ('/seguridad/remisiones/uad/requerimientos', 'POST', true, false),
    ('/seguridad/remisiones/uad/requerimientos', 'GET', true, false)
ON CONFLICT (path, http_method) DO UPDATE SET activo = true, publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM (VALUES
          ('/seguridad/remisiones', 'POST', 'ADMIN'),
          ('/seguridad/remisiones', 'POST', 'SPB_ANALISTA'),
          ('/seguridad/remisiones', 'POST', 'SPB_CENTRAL'),
          ('/seguridad/remisiones', 'GET', 'ADMIN'),
          ('/seguridad/remisiones', 'GET', 'SPB_ANALISTA'),
          ('/seguridad/remisiones', 'GET', 'SPB_COORDINACION'),
          ('/seguridad/remisiones', 'GET', 'SPB_CENTRAL'),
          ('/seguridad/remisiones-recibidas', 'GET', 'ADMIN'),
          ('/seguridad/remisiones-recibidas', 'GET', 'EA_COORDINACION'),
          ('/seguridad/remisiones-recibidas', 'GET', 'ALMA_APH'),
          ('/seguridad/remisiones/{id}/uad-consecutivo', 'PATCH', 'ADMIN'),
          ('/seguridad/remisiones/{id}/uad-consecutivo', 'PATCH', 'SPB_ANALISTA'),
          ('/seguridad/remisiones/{id}/uad-radicado', 'PATCH', 'ADMIN'),
          ('/seguridad/remisiones/{id}/uad-radicado', 'PATCH', 'SPB_ANALISTA'),
          ('/seguridad/remisiones/uad/requerimientos', 'POST', 'ADMIN'),
          ('/seguridad/remisiones/uad/requerimientos', 'POST', 'SPB_ANALISTA'),
          ('/seguridad/remisiones/uad/requerimientos', 'GET', 'ADMIN'),
          ('/seguridad/remisiones/uad/requerimientos', 'GET', 'SPB_ANALISTA'),
          ('/seguridad/remisiones/uad/requerimientos', 'GET', 'SPB_COORDINACION')
     ) AS v(path, metodo, rol)
JOIN endpoint e ON e.path = v.path AND e.http_method = v.metodo
JOIN rol r ON r.codigo = v.rol
ON CONFLICT (idendpoint, idrol) DO NOTHING;

COMMIT;
