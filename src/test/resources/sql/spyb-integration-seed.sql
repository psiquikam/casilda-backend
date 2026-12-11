-- Fixture SPyB para pruebas de integración. Reproduce los permisos de database/update_spyb_registros.sql con ids
-- explícitos y altos: integration-seed.sql inserta rutas con id fijo sin ajustar la secuencia, y otras pruebas
-- crean usuarios con la secuencia en el mismo contenedor. Se ejecuta después de integration-seed.sql.

INSERT INTO rol (id, codigo, nombre, activo) VALUES
    (9200, 'SPB_CENTRAL', 'Central de monitoreo', true),
    (9201, 'SPB_ANALISTA', 'Analista de riesgos', true),
    (9202, 'SPB_COORDINACION', 'Coordinación de Seguridad', true)
ON CONFLICT (id) DO UPDATE SET codigo = EXCLUDED.codigo, nombre = EXCLUDED.nombre, activo = true;

-- Casilda2024! (mismo hash que integration-seed.sql). Datos ficticios.
INSERT INTO usuario (id, email, password, nombre, activo, fechacreacion, fechaactualizacion, idrol) VALUES
    (9200, 'spb.central@udea.edu.co', '$2a$10$rjll9Epf8UWi7HeH5kmBaulRKTHMP7TZ8/zWEmpadDn7SFdXpjKru', 'Operadora Central de prueba', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 9200),
    (9203, 'spb.central2@udea.edu.co', '$2a$10$rjll9Epf8UWi7HeH5kmBaulRKTHMP7TZ8/zWEmpadDn7SFdXpjKru', 'Operador Central 2 de prueba', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 9200),
    (9201, 'spb.analista@udea.edu.co', '$2a$10$rjll9Epf8UWi7HeH5kmBaulRKTHMP7TZ8/zWEmpadDn7SFdXpjKru', 'Analista de prueba', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 9201),
    (9202, 'spb.coord@udea.edu.co', '$2a$10$rjll9Epf8UWi7HeH5kmBaulRKTHMP7TZ8/zWEmpadDn7SFdXpjKru', 'Coordinación SPyB de prueba', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 9202)
ON CONFLICT (id) DO UPDATE SET email = EXCLUDED.email, password = EXCLUDED.password, nombre = EXCLUDED.nombre,
    idrol = EXCLUDED.idrol, activo = true;

INSERT INTO usuariorol (idusuario, idrol) VALUES (9200, 9200), (9203, 9200), (9201, 9201), (9202, 9202)
ON CONFLICT (idusuario, idrol) DO NOTHING;

INSERT INTO endpoint (id, path, http_method, activo, publico) VALUES
    (1000, '/seguridad/registros', 'POST', true, false),
    (1001, '/seguridad/registros', 'GET', true, false),
    (1002, '/seguridad/registros/{id}', 'GET', true, false),
    (1003, '/seguridad/registros/{id}/evidencias', 'POST', true, false),
    (1004, '/seguridad/registros/{id}/evidencias/{idEvidencia}', 'GET', true, false)
ON CONFLICT (id) DO UPDATE SET path = EXCLUDED.path, http_method = EXCLUDED.http_method, activo = true, publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id FROM endpoint e JOIN rol r ON r.codigo IN ('SPB_CENTRAL', 'SPB_ANALISTA', 'SPB_COORDINACION', 'ADMIN')
WHERE e.id BETWEEN 1000 AND 1004
ON CONFLICT (idendpoint, idrol) DO NOTHING;

-- F3: solicitudes de acompañamiento (database/update_spyb_solicitudes.sql).
INSERT INTO endpoint (id, path, http_method, activo, publico) VALUES
    (1005, '/solicitudes/acompanamiento/{id}/evidencias', 'POST', true, false),
    (1006, '/seguridad/solicitudes-acompanamiento', 'GET', true, false),
    (1007, '/seguridad/solicitudes-acompanamiento/{id}/asignacion', 'PATCH', true, false)
ON CONFLICT (id) DO UPDATE SET path = EXCLUDED.path, http_method = EXCLUDED.http_method, activo = true, publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id FROM endpoint e JOIN rol r ON r.codigo IN ('SPB_CENTRAL', 'SPB_ANALISTA', 'SPB_COORDINACION')
WHERE (e.path, e.http_method) IN (('/solicitudes/acompanamiento', 'POST'), ('/solicitudes/acompanamiento/{id}/evidencias', 'POST'),
                                  ('/personas/**', 'GET'), ('/seguridad/solicitudes-acompanamiento', 'GET'))
ON CONFLICT (idendpoint, idrol) DO NOTHING;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT 1006, r.id FROM rol r WHERE r.codigo = 'ADMIN'
ON CONFLICT (idendpoint, idrol) DO NOTHING;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT 1007, r.id FROM rol r WHERE r.codigo IN ('SPB_CENTRAL', 'SPB_ANALISTA')
ON CONFLICT (idendpoint, idrol) DO NOTHING;

INSERT INTO mediosolicitud (id, nombre) VALUES (2, 'Virtual') ON CONFLICT (id) DO NOTHING;
INSERT INTO tiposolicitud (id, nombre) VALUES (2, 'Indirecta') ON CONFLICT (id) DO NOTHING;

-- F4: gestión del analista (database/update_spyb_gestion.sql).
INSERT INTO endpoint (id, path, http_method, activo, publico) VALUES
    (1010, '/seguridad/analista/conteos', 'GET', true, false),
    (1011, '/seguridad/analista/bandeja', 'GET', true, false),
    (1012, '/seguridad/casos/sugerencias-vinculacion', 'GET', true, false),
    (1013, '/seguridad/registros/{id}/observaciones', 'POST', true, false),
    (1014, '/seguridad/registros/{id}/vincular-caso', 'POST', true, false),
    (1015, '/seguridad/registros/{id}/declarar-independiente', 'POST', true, false),
    (1016, '/seguridad/registros/{id}/solicitar-subsanacion', 'POST', true, false),
    (1017, '/seguridad/registros/{id}/crear-caso', 'POST', true, false)
ON CONFLICT (id) DO UPDATE SET path = EXCLUDED.path, http_method = EXCLUDED.http_method, activo = true, publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id FROM endpoint e JOIN rol r ON r.codigo IN ('SPB_ANALISTA', 'SPB_COORDINACION', 'ADMIN')
WHERE e.id BETWEEN 1010 AND 1012
ON CONFLICT (idendpoint, idrol) DO NOTHING;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT 1013, r.id FROM rol r WHERE r.codigo IN ('SPB_ANALISTA', 'SPB_CENTRAL')
ON CONFLICT (idendpoint, idrol) DO NOTHING;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id FROM endpoint e JOIN rol r ON r.codigo = 'SPB_ANALISTA'
WHERE e.id BETWEEN 1014 AND 1017
ON CONFLICT (idendpoint, idrol) DO NOTHING;
