-- =====================================================================================================
-- Módulo UAD Equipos 3 y 4 — Entrega 4 (integración: ADMIN y coordinación, decisiones estructuradas,
-- remisión a la Ruta)
-- Decisiones: UAD_INTEGRACION_DECISIONES.md del 2026-12-15 (P2, P3, P5, T6). Guía: docs/UAD_BACKEND_ENTREGA4.md.
--
-- REQUISITO: haber ejecutado database/uad_modulo_entrega1.sql, uad_modulo_entrega2.sql y uad_modulo_entrega3.sql.
-- CUÁNDO EJECUTAR: después de desplegar el backend de esta entrega. Las columnas y la tabla nuevas las crea
-- Hibernate (ddl-auto: update); la sección 1 deja el DDL equivalente como documentación y es inocua si ya existen.
-- Idempotente: se puede ejecutar más de una vez.
--
-- QUÉ HACE
--   1. DDL documental (T6): columnas nullable de la decisión en uad_noticia, de la remisión por competencia en
--      uad_caso, y la tabla uad_remision_ruta.
--   2. Registra la ruta nueva POST /uad/casos/*/remisiones-ruta y la autoriza a UAD_EQUIPO_3 y UAD_EQUIPO_4.
--   3. ADMIN (P2): todas las rutas UAD de bandejas y casos, lectura y escritura. Actúa como ambos equipos.
--   4. UAD_COORDINACION (P2): solo las rutas GET de bandejas, casos, evidencias y maestros UAD. Sin escritura.
--
-- MATRIZ DE PERMISOS RESULTANTE
--   UAD_EQUIPO_3 / UAD_EQUIPO_4 : sin cambios + POST /uad/casos/*/remisiones-ruta. Competencia en UadNoticiaService
--                                 y UadCasoService.
--   ADMIN                       : todas las rutas UAD (GET, POST, PATCH). Lectura global y escritura como ambos equipos.
--   UAD_COORDINACION            : GET de todas las rutas UAD. Lectura global. Una escritura responde 403 SIN_PERMISO
--                                 (en el filtro, porque la ruta no está autorizada; y en el servicio, por si acaso).
--   USUARIO                     : sin cambios (/mis-reportes y respuesta a la solicitud, entrega 3).
--   PÚBLICO                     : sin cambios (POST /uad/noticias-anonimas), ahora con límite de envíos (429).
--
-- QUÉ NO HACE: no asigna roles a usuarios. No da a ADMIN ni a la coordinación las rutas de «Mis reportes»
-- (son de la persona usuaria, no del módulo de gestión).
--
-- DECISIÓN PENDIENTE DE RATIFICACIÓN JURÍDICA: el catálogo de roles (§1 y §3) dice que la jerarquía no da acceso
-- irrestricto a expedientes reservados. P2 lo amplía para ADMIN y coordinación (D-UAD-03, 2026-12-15).
-- =====================================================================================================

BEGIN;

-- 1. DDL documental (Hibernate ya lo crea con ddl-auto: update) -------------------------------------
ALTER TABLE uad_noticia ADD COLUMN IF NOT EXISTS decision_tipo varchar(25);
ALTER TABLE uad_noticia ADD COLUMN IF NOT EXISTS decision_fecha timestamp(6) with time zone;
ALTER TABLE uad_noticia ADD COLUMN IF NOT EXISTS decision_profesional varchar(200);
ALTER TABLE uad_noticia ADD COLUMN IF NOT EXISTS decision_equipo varchar(10);
ALTER TABLE uad_noticia ADD COLUMN IF NOT EXISTS decision_observaciones text;
ALTER TABLE uad_noticia ADD COLUMN IF NOT EXISTS decision_causal_codigo varchar(60);
ALTER TABLE uad_noticia ADD COLUMN IF NOT EXISTS decision_entidad_codigo varchar(60);
ALTER TABLE uad_noticia ADD COLUMN IF NOT EXISTS decision_fecha_remision date;
ALTER TABLE uad_noticia ADD COLUMN IF NOT EXISTS decision_justificacion text;

ALTER TABLE uad_caso ADD COLUMN IF NOT EXISTS remision_entidad_codigo varchar(60);
ALTER TABLE uad_caso ADD COLUMN IF NOT EXISTS remision_fecha_remision date;
ALTER TABLE uad_caso ADD COLUMN IF NOT EXISTS remision_justificacion text;
ALTER TABLE uad_caso ADD COLUMN IF NOT EXISTS remision_fecha_registro timestamp(6) with time zone;
ALTER TABLE uad_caso ADD COLUMN IF NOT EXISTS remision_profesional varchar(200);
ALTER TABLE uad_caso ADD COLUMN IF NOT EXISTS remision_equipo varchar(10);

-- Columnas de auditoría iguales a las de las demás tablas uad_* (Auditable).
CREATE TABLE IF NOT EXISTS uad_remision_ruta (
    id               uuid PRIMARY KEY,
    iduadcaso        uuid         NOT NULL REFERENCES uad_caso (id),
    caso_id          varchar(40)  NOT NULL,
    actor_destino    varchar(20)  NOT NULL,
    motivo           text         NOT NULL,
    fecha            timestamp(6) with time zone NOT NULL,
    profesional      varchar(200),
    equipo           varchar(10),
    fase             varchar(12)  NOT NULL,
    estado_recepcion varchar(25)  NOT NULL,
    created_at       timestamp(6) with time zone,
    created_by       varchar(255),
    modified_at      timestamp(6) with time zone,
    modified_by      varchar(255)
);
CREATE INDEX IF NOT EXISTS ix_uad_remision_ruta_caso ON uad_remision_ruta (iduadcaso, fecha);

-- 2. Ruta nueva ---------------------------------------------------------------------------------------
INSERT INTO endpoint (path, http_method, activo, publico) VALUES
    ('/uad/casos/*/remisiones-ruta', 'POST', true, false)
ON CONFLICT (path, http_method) DO UPDATE SET activo = EXCLUDED.activo, publico = EXCLUDED.publico;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo IN ('UAD_EQUIPO_3', 'UAD_EQUIPO_4')
WHERE e.path = '/uad/casos/*/remisiones-ruta' AND e.http_method = 'POST'
ON CONFLICT (idendpoint, idrol) DO NOTHING;

-- 3. ADMIN: todas las rutas UAD de gestión (lectura y escritura) --------------------------------------
INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo = 'ADMIN'
WHERE (e.path, e.http_method) IN (
          ('/uad/contexto', 'GET'),
          ('/uad/noticias', 'GET'),
          ('/uad/noticias/*', 'GET'),
          ('/uad/noticias/*/clasificacion', 'POST'),
          ('/uad/noticias/*/casos-asociados', 'GET'),
          ('/uad/noticias/*/decisiones', 'POST'),
          ('/uad/noticias/*/historial', 'GET'),
          ('/uad/evidencias/*/descarga', 'GET'),
          ('/maestros/uad-causales-inhibitorio', 'GET'),
          ('/maestros/uad-entidades-remision', 'GET'),
          ('/maestros/uad-tipos-solicitud-informacion', 'GET'),
          ('/uad/casos', 'GET'),
          ('/uad/casos/*', 'GET'),
          ('/uad/casos/*/expediente', 'PATCH'),
          ('/uad/casos/*/actuaciones/catalogo', 'GET'),
          ('/uad/casos/*/actuaciones', 'POST'),
          ('/uad/casos/*/historial', 'GET'),
          ('/uad/casos/*/traslado-decision', 'POST'),
          ('/uad/casos/*/remisiones-competencia', 'POST'),
          ('/uad/casos/*/remisiones-ruta', 'POST'),
          ('/uad/casos/*/evidencias', 'GET'))
ON CONFLICT (idendpoint, idrol) DO NOTHING;

-- 4. UAD_COORDINACION: solo lectura (GET) --------------------------------------------------------------
INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id
FROM endpoint e
JOIN rol r ON r.codigo = 'UAD_COORDINACION'
WHERE (e.path, e.http_method) IN (
          ('/uad/contexto', 'GET'),
          ('/uad/noticias', 'GET'),
          ('/uad/noticias/*', 'GET'),
          ('/uad/noticias/*/casos-asociados', 'GET'),
          ('/uad/noticias/*/historial', 'GET'),
          ('/uad/evidencias/*/descarga', 'GET'),
          ('/maestros/uad-causales-inhibitorio', 'GET'),
          ('/maestros/uad-entidades-remision', 'GET'),
          ('/maestros/uad-tipos-solicitud-informacion', 'GET'),
          ('/uad/casos', 'GET'),
          ('/uad/casos/*', 'GET'),
          ('/uad/casos/*/actuaciones/catalogo', 'GET'),
          ('/uad/casos/*/historial', 'GET'),
          ('/uad/casos/*/evidencias', 'GET'))
ON CONFLICT (idendpoint, idrol) DO NOTHING;

COMMIT;
