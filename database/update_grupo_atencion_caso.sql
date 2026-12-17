-- Grupo de atención (matriz VBG §9) guardado en el caso, con asignación manual.
-- Identificador para controlmigracion: 20261216_06_grupo_atencion_caso
-- Se puede repetir sin efecto. Los casos anteriores quedan con grupo pendiente hasta que se guarde una pestaña;
-- mientras tanto el servicio muestra el grupo calculado.
BEGIN;

ALTER TABLE caso ADD COLUMN IF NOT EXISTS grupoatencionvbg integer;
ALTER TABLE caso ADD COLUMN IF NOT EXISTS grupoatencionmanual boolean NOT NULL DEFAULT false;
ALTER TABLE caso DROP CONSTRAINT IF EXISTS caso_grupoatencionvbg_check;
ALTER TABLE caso ADD CONSTRAINT caso_grupoatencionvbg_check
    CHECK (grupoatencionvbg IS NULL OR grupoatencionvbg BETWEEN 1 AND 6);

SELECT setval(
    pg_get_serial_sequence('endpoint', 'id'),
    GREATEST(COALESCE((SELECT MAX(id) FROM endpoint), 1),
             nextval(pg_get_serial_sequence('endpoint', 'id'))),
    true
);

INSERT INTO endpoint (path, http_method, activo, publico) VALUES
    ('/casos/{id}/grupo-atencion', 'PUT', true, false)
ON CONFLICT (path, http_method) DO UPDATE SET activo = true, publico = false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id FROM endpoint e
JOIN rol r ON r.codigo IN ('ADMIN', 'COORDINADOR', 'PROFESIONAL')
WHERE e.path = '/casos/{id}/grupo-atencion' AND e.http_method = 'PUT'
ON CONFLICT (idendpoint, idrol) DO NOTHING;

COMMIT;
