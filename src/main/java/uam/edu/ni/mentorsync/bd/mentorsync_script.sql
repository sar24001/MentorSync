CREATE DATABASE mentorsync_db;

-- Creación de los esquemas
CREATE SCHEMA mentorsync_seguridad;
CREATE SCHEMA mentorsync_academico;

-- Tabla de usuarios
CREATE TABLE IF NOT EXISTS mentorsync_seguridad.usuarios (
                                                             id BIGSERIAL PRIMARY KEY,
                                                             carnet VARCHAR(20) NOT NULL UNIQUE,
    nombre VARCHAR(100) NOT NULL,
    correo VARCHAR(100) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL CONSTRAINT usuarios_password_hash
        CHECK (password ~ '^pbkdf2:[0-9a-fA-F]{32}:[0-9a-fA-F]{64}$'),
    rol VARCHAR(20) NOT NULL, -- 'COORDINADOR', 'TUTOR', 'ESTUDIANTE'
    carrera VARCHAR(80),
    promedio DOUBLE PRECISION,
    horas_acumuladas DOUBLE PRECISION DEFAULT 0.0,
    activo BOOLEAN DEFAULT TRUE
    );

-- Tabla de las asignaturas
CREATE TABLE IF NOT EXISTS mentorsync_academico.asignaturas (
                                                                id BIGSERIAL PRIMARY KEY,
                                                                codigo VARCHAR(20) NOT NULL UNIQUE,
    nombre VARCHAR(100) NOT NULL UNIQUE,
    activa BOOLEAN NOT NULL DEFAULT TRUE
    );

-- Tabla de tutorías
CREATE TABLE IF NOT EXISTS mentorsync_academico.tutorias (
                                                             id BIGSERIAL PRIMARY KEY,
                                                             tutor_id BIGINT NOT NULL,
                                                             estudiante_id BIGINT NOT NULL,
                                                             asignatura_id BIGINT NOT NULL,
                                                             fecha DATE NOT NULL,
                                                             hora_inicio TIME NOT NULL,
                                                             hora_fin TIME NOT NULL,
                                                             estado VARCHAR(20) NOT NULL DEFAULT 'PROGRAMADA', -- 'PROGRAMADA', 'REALIZADA', 'VALIDADA', 'CANCELADA'
    nota_inicial DOUBLE PRECISION,
    nota_final DOUBLE PRECISION,
    observaciones VARCHAR(255),
    recordatorio_enviado BOOLEAN NOT NULL DEFAULT FALSE,

    -- Llaves foráneas cruzadas entre schemas
    CONSTRAINT fk_tutoria_tutor
    FOREIGN KEY (tutor_id) REFERENCES mentorsync_seguridad.usuarios(id) ON DELETE RESTRICT,
    CONSTRAINT fk_tutoria_estudiante
    FOREIGN KEY (estudiante_id) REFERENCES mentorsync_seguridad.usuarios(id) ON DELETE RESTRICT,
    CONSTRAINT fk_tutoria_asignatura
    FOREIGN KEY (asignatura_id) REFERENCES mentorsync_academico.asignaturas(id) ON DELETE RESTRICT
    );

CREATE TABLE IF NOT EXISTS mentorsync_academico.tutor_asignaturas (
                                                        tutor_id bigint not null references mentorsync_seguridad.usuarios(id) on delete cascade,
                                                        asignatura_id bigint not null references mentorsync_academico.asignaturas(id) on delete cascade,
                                                        nota_aprobacion numeric(5,2) not null check (nota_aprobacion between 85 and 100),
                                                        primary key (tutor_id, asignatura_id)
);

-- Inserciones de datos en las tablas
INSERT INTO mentorsync_seguridad.usuarios (carnet, nombre, correo, password, rol, carrera, promedio, horas_acumuladas, activo) VALUES
                                                                                                                                   ('10000001', 'Ing. Elena Martínez', 'elena.martinez@uamv.edu.ni', 'pbkdf2:dbee5e2a7dfc06998a0f01ff8f53ee17:5d44b0909b6ff5e2bbf45e0e5d8a523d4a5c45aa3ab797af955a488acc3074bf', 'COORDINADOR', 'Ingeniería en Sistemas', NULL, 0.0, TRUE),
                                                                                                                                   ('20220101', 'Carlos Mendoza', 'carlos.mendoza@uamv.edu.ni', 'pbkdf2:b1e7a8fd85f21be391671688abf75f27:faa99ad97e5a95a3f24ef5d3a68e216af40fde7462bc376e719f8234d015ef05', 'TUTOR', 'Ingeniería en Sistemas', 91.5, 4.0, TRUE),
                                                                                                                                   ('20220102', 'Sofía Castellón', 'sofia.castellon@uamv.edu.ni', 'pbkdf2:bbf24c5c3d08133e6a9f7e238b6560aa:423e01bc63d317de2ba7d0296c26f0f33a8c849e2bb8b50f270ffb628b57e7d7', 'TUTOR', 'Ingeniería Industrial', 88.0, 2.0, TRUE),
                                                                                                                                   ('20240201', 'Diego Morales', 'diego.morales@uamv.edu.ni', 'pbkdf2:b0137496c4c83063b7726c01293eb369:00b841b0e75aa2d1f8bc63b1f978617e025c6590313ef67ecf26329360462b35', 'ESTUDIANTE', 'Ingeniería en Sistemas', 72.0, 0.0, TRUE),
                                                                                                                                   ('20240202', 'Valeria Gómez', 'valeria.gomez@uamv.edu.ni', 'pbkdf2:681dab57ce57f1ccc913dd2558087679:017370c80e28cfe6090feb8f469caac28ed4400041070b8a2432e28388a76974', 'ESTUDIANTE', 'Ingeniería Civil', 68.5, 0.0, TRUE);

INSERT INTO mentorsync_academico.asignaturas (codigo, nombre) VALUES
                                                                  ('SIS-201', 'Programación Orientada a Objetos'),
                                                                  ('MAT-101', 'Cálculo I'),
                                                                  ('FIS-305', 'Física Aplicada'),
                                                                  ('MAT-103', 'Álgebra Lineal');

INSERT INTO mentorsync_academico.tutorias (tutor_id, estudiante_id, asignatura_id, fecha, hora_inicio, hora_fin, estado, nota_inicial, nota_final, observaciones) VALUES
                                                                                                                                                                      (2, 4, 1, '2026-11-18', '14:00:00', '16:00:00', 'VALIDADA', 58.0, 84.0, 'Excelente avance en herencia y polimorfismo'),
                                                                                                                                                                      (3, 5, 2, '2026-11-20', '10:00:00', '12:00:00', 'REALIZADA', 62.0, NULL, 'Pendiente de aprobación de horas por coordinación'),
                                                                                                                                                                      (2, 5, 3, '2026-11-25', '15:00:00', '17:00:00', 'PROGRAMADA', NULL, NULL, 'Repaso previo al examen parcial');
ALTER TABLE mentorsync_academico.tutorias
    ADD COLUMN calificacion_tutor INTEGER,
ADD COLUMN comentario_estudiante VARCHAR(255),
ADD COLUMN motivo_cancelacion VARCHAR(255),
ADD COLUMN confirmada_estudiante BOOLEAN DEFAULT FALSE;
