-- Requiere migration_primer_contacto_psicologia.sql y update_seguimientos_remisiones_alma.sql.
-- Ejecutar antes de habilitar el backend con remisiones por caso.
BEGIN;

CREATE UNIQUE INDEX IF NOT EXISTS ux_casopsicologia_id_codigo ON casopsicologia (id, codigo);

ALTER TABLE derivacioninternaalma ALTER COLUMN idatencion DROP NOT NULL;
ALTER TABLE derivacioninternaalma ADD COLUMN IF NOT EXISTS idcasopsicologia bigint;
ALTER TABLE derivacioninternaalma ADD COLUMN IF NOT EXISTS codigocasopsicologia varchar(16);
ALTER TABLE derivacioninternaalma ADD COLUMN IF NOT EXISTS idcaso bigint REFERENCES caso(id);

ALTER TABLE rutaexternaalma ALTER COLUMN idatencion DROP NOT NULL;
ALTER TABLE rutaexternaalma ADD COLUMN IF NOT EXISTS idcasopsicologia bigint;
ALTER TABLE rutaexternaalma ADD COLUMN IF NOT EXISTS codigocasopsicologia varchar(16);
ALTER TABLE rutaexternaalma ADD COLUMN IF NOT EXISTS idcaso bigint REFERENCES caso(id);

DO $$
DECLARE
    tabla text;
BEGIN
    FOREACH tabla IN ARRAY ARRAY['derivacioninternaalma', 'rutaexternaalma'] LOOP
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid=tabla::regclass
                       AND conname='ck_' || tabla || '_contexto') THEN
            EXECUTE format('ALTER TABLE %I ADD CONSTRAINT %I CHECK '
                || '(num_nonnulls(idatencion,idcasopsicologia,idcaso)=1 '
                || 'AND ((idcasopsicologia IS NULL) = (codigocasopsicologia IS NULL)))',
                tabla, 'ck_' || tabla || '_contexto');
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid=tabla::regclass
                       AND conname='fk_' || tabla || '_casopsicologia') THEN
            EXECUTE format('ALTER TABLE %I ADD CONSTRAINT %I FOREIGN KEY '
                || '(idcasopsicologia,codigocasopsicologia) REFERENCES casopsicologia(id,codigo)',
                tabla, 'fk_' || tabla || '_casopsicologia');
        END IF;
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid=tabla::regclass
                       AND conname='fk_' || tabla || '_caso') THEN
            EXECUTE format('ALTER TABLE %I ADD CONSTRAINT %I FOREIGN KEY (idcaso) REFERENCES caso(id)',
                tabla, 'fk_' || tabla || '_caso');
        END IF;
    END LOOP;
END $$;

CREATE INDEX IF NOT EXISTS idx_derivacion_alma_casopsicologia ON derivacioninternaalma (idcasopsicologia, id);
CREATE INDEX IF NOT EXISTS idx_derivacion_alma_caso ON derivacioninternaalma (idcaso, id);
CREATE INDEX IF NOT EXISTS idx_ruta_alma_casopsicologia ON rutaexternaalma (idcasopsicologia, id);
CREATE INDEX IF NOT EXISTS idx_ruta_alma_caso ON rutaexternaalma (idcaso, id);

INSERT INTO endpoint (path, http_method, activo, publico) VALUES
    ('/alma/derivaciones/internas', 'POST', true, false),
    ('/alma/derivaciones/internas', 'GET', true, false),
    ('/alma/derivaciones/internas/{idDerivacion}', 'PATCH', true, false),
    ('/alma/derivaciones/internas/{idDerivacion}/seguimientos', 'POST', true, false),
    ('/alma/rutas-externas', 'POST', true, false),
    ('/alma/rutas-externas', 'GET', true, false),
    ('/alma/rutas-externas/{idRuta}', 'PATCH', true, false),
    ('/alma/rutas-externas/{idRuta}/seguimientos', 'POST', true, false)
ON CONFLICT (path, http_method) DO UPDATE SET activo=true, publico=false;

INSERT INTO endpointrole (idendpoint, idrol)
SELECT e.id, r.id FROM endpoint e JOIN rol r ON r.codigo IN ('ADMIN', 'TECNICO_APH', 'PROFESIONAL')
WHERE (e.path='/alma/derivaciones/internas' AND e.http_method IN ('GET','POST'))
   OR (e.path='/alma/derivaciones/internas/{idDerivacion}' AND e.http_method='PATCH')
   OR (e.path='/alma/derivaciones/internas/{idDerivacion}/seguimientos' AND e.http_method='POST')
   OR (e.path='/alma/rutas-externas' AND e.http_method IN ('GET','POST'))
   OR (e.path='/alma/rutas-externas/{idRuta}' AND e.http_method='PATCH')
   OR (e.path='/alma/rutas-externas/{idRuta}/seguimientos' AND e.http_method='POST')
ON CONFLICT (idendpoint, idrol) DO NOTHING;

COMMIT;
