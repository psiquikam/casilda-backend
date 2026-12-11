-- Ejecutar después de desplegar las entidades que mapean estas columnas.
BEGIN;

ALTER TABLE derivacioninternaalma
    ADD COLUMN IF NOT EXISTS fechacierre timestamp with time zone,
    ADD COLUMN IF NOT EXISTS idusuariocierre bigint REFERENCES usuario(id);

ALTER TABLE rutaexternaalma
    ADD COLUMN IF NOT EXISTS fechacierre timestamp with time zone,
    ADD COLUMN IF NOT EXISTS idusuariocierre bigint REFERENCES usuario(id);

ALTER TABLE seguimientoremisionalma
    ADD COLUMN IF NOT EXISTS observaciones varchar(500);

COMMIT;
