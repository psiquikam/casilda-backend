-- Control manual por base de datos. No ejecuta ni registra migraciones existentes.
CREATE TABLE IF NOT EXISTS controlmigracion (
    identificador VARCHAR(255) PRIMARY KEY,
    descripcion TEXT NOT NULL,
    archivo VARCHAR(500),
    sha256 VARCHAR(64),
    pull_request INTEGER,
    commit_codigo VARCHAR(40),
    estado VARCHAR(20) NOT NULL DEFAULT 'POR_VERIFICAR',
    fecha_aplicacion TIMESTAMPTZ,
    fecha_verificacion TIMESTAMPTZ,
    evidencia TEXT,
    registrado_por VARCHAR(255) NOT NULL,
    fecha_registro TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT controlmigracion_identificador_no_vacio CHECK (btrim(identificador) <> ''),
    CONSTRAINT controlmigracion_descripcion_no_vacia CHECK (btrim(descripcion) <> ''),
    CONSTRAINT controlmigracion_registrado_por_no_vacio CHECK (btrim(registrado_por) <> ''),
    CONSTRAINT controlmigracion_estado_valido CHECK (
        estado IN ('POR_VERIFICAR', 'PENDIENTE', 'APLICADA', 'NO_REQUERIDA')
    ),
    CONSTRAINT controlmigracion_sha256_valido CHECK (sha256 IS NULL OR sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT controlmigracion_pr_valido CHECK (pull_request IS NULL OR pull_request > 0),
    CONSTRAINT controlmigracion_evidencia_requerida CHECK (
        estado NOT IN ('APLICADA', 'NO_REQUERIDA')
        OR (evidencia IS NOT NULL AND btrim(evidencia) <> '' AND fecha_verificacion IS NOT NULL)
    )
);
