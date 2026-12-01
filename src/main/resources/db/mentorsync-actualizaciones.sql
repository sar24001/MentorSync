DO $migracion$
DECLARE
    duplicada RECORD;
BEGIN
    ALTER TABLE mentorsync_academico.asignaturas ADD COLUMN IF NOT EXISTS codigo VARCHAR(20);
    ALTER TABLE mentorsync_academico.asignaturas ADD COLUMN IF NOT EXISTS nombre VARCHAR(100);

    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'mentorsync_academico' AND table_name = 'asignaturas' AND column_name = 'activo'
    ) AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'mentorsync_academico' AND table_name = 'asignaturas' AND column_name = 'activa'
    ) THEN
        ALTER TABLE mentorsync_academico.asignaturas RENAME COLUMN activo TO activa;
    END IF;

    ALTER TABLE mentorsync_academico.asignaturas ADD COLUMN IF NOT EXISTS activa BOOLEAN DEFAULT TRUE;
    UPDATE mentorsync_academico.asignaturas SET activa = TRUE WHERE activa IS NULL;
    ALTER TABLE mentorsync_academico.asignaturas ALTER COLUMN activa SET DEFAULT TRUE;
    ALTER TABLE mentorsync_academico.asignaturas ALTER COLUMN activa SET NOT NULL;

    CREATE TABLE IF NOT EXISTS mentorsync_academico.tutor_asignaturas (
        tutor_id BIGINT NOT NULL REFERENCES mentorsync_seguridad.usuarios(id) ON DELETE CASCADE,
        asignatura_id BIGINT NOT NULL REFERENCES mentorsync_academico.asignaturas(id) ON DELETE RESTRICT,
        nota_aprobacion NUMERIC(5,2) NOT NULL CHECK (nota_aprobacion BETWEEN 85 AND 100),
        PRIMARY KEY (tutor_id, asignatura_id)
    );

    FOR duplicada IN
        SELECT id, principal FROM (
            SELECT id, MIN(id) OVER (
                PARTITION BY LOWER(REGEXP_REPLACE(BTRIM(nombre), '[[:space:]]+', ' ', 'g'))
            ) AS principal
            FROM mentorsync_academico.asignaturas WHERE nombre IS NOT NULL AND BTRIM(nombre) <> ''
        ) materias WHERE id <> principal
    LOOP
        UPDATE mentorsync_academico.asignaturas principal
        SET activa = principal.activa OR repetida.activa
        FROM mentorsync_academico.asignaturas repetida
        WHERE principal.id = duplicada.principal AND repetida.id = duplicada.id;

        INSERT INTO mentorsync_academico.tutor_asignaturas(tutor_id, asignatura_id, nota_aprobacion)
        SELECT tutor_id, duplicada.principal, nota_aprobacion
        FROM mentorsync_academico.tutor_asignaturas WHERE asignatura_id = duplicada.id
        ON CONFLICT (tutor_id, asignatura_id) DO UPDATE
        SET nota_aprobacion = GREATEST(tutor_asignaturas.nota_aprobacion, EXCLUDED.nota_aprobacion);

        UPDATE mentorsync_academico.tutorias SET asignatura_id = duplicada.principal WHERE asignatura_id = duplicada.id;
        DELETE FROM mentorsync_academico.tutor_asignaturas WHERE asignatura_id = duplicada.id;
        DELETE FROM mentorsync_academico.asignaturas WHERE id = duplicada.id;
    END LOOP;

    UPDATE mentorsync_academico.asignaturas
    SET nombre = REGEXP_REPLACE(BTRIM(nombre), '[[:space:]]+', ' ', 'g')
    WHERE nombre IS NOT NULL;

    CREATE UNIQUE INDEX IF NOT EXISTS asignaturas_nombre_unico ON mentorsync_academico.asignaturas(nombre);
END;
$migracion$;
ALTER TABLE mentorsync_academico.asignaturas
    ADD COLUMN IF NOT EXISTS activo BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE IF NOT EXISTS mentorsync_academico.tutor_asignaturas (
    tutor_id BIGINT NOT NULL REFERENCES mentorsync_seguridad.usuarios(id) ON DELETE CASCADE,
    asignatura_id BIGINT NOT NULL REFERENCES mentorsync_academico.asignaturas(id) ON DELETE RESTRICT,
    nota_aprobacion NUMERIC(5,2) NOT NULL CHECK (nota_aprobacion BETWEEN 85 AND 100),
    PRIMARY KEY (tutor_id, asignatura_id)
);

ALTER TABLE mentorsync_academico.tutorias
    ADD COLUMN IF NOT EXISTS recordatorio_enviado BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS calificacion_tutor INTEGER,
    ADD COLUMN IF NOT EXISTS comentario_estudiante VARCHAR(255),
    ADD COLUMN IF NOT EXISTS motivo_cancelacion VARCHAR(255),
    ADD COLUMN IF NOT EXISTS confirmada_estudiante BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS modalidad VARCHAR(12) NOT NULL DEFAULT 'PRESENCIAL'
        CHECK (modalidad IN ('PRESENCIAL', 'VIRTUAL')),
    ADD COLUMN IF NOT EXISTS grupo_id UUID;

CREATE INDEX IF NOT EXISTS idx_tutorias_grupo
    ON mentorsync_academico.tutorias (grupo_id) WHERE grupo_id IS NOT NULL;

ALTER TABLE mentorsync_seguridad.usuarios
    ADD COLUMN IF NOT EXISTS recuperacion_hash VARCHAR(64),
    ADD COLUMN IF NOT EXISTS recuperacion_expira TIMESTAMPTZ;
