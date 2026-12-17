-- UAD: noticias creadas desde Equipo de Atención, una por solicitud.
-- Identificador para controlmigracion: 20261216_02_uad_referencia_origen
-- Se puede repetir sin efecto.
BEGIN;
ALTER TABLE uad_noticia ADD COLUMN IF NOT EXISTS referencia_origen character varying(40);
CREATE UNIQUE INDEX IF NOT EXISTS uk_uad_noticia_referencia_origen ON uad_noticia (referencia_origen);
COMMIT;
