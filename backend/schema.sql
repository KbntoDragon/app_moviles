CREATE TABLE IF NOT EXISTS usuarios (
    id BIGSERIAL PRIMARY KEY,
    nombre TEXT NOT NULL,
    correo TEXT NOT NULL UNIQUE,
    contrasena TEXT NOT NULL,
    fecha_registro BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS tickets (
    id BIGSERIAL PRIMARY KEY,
    usuario_id BIGINT NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    titulo TEXT NOT NULL,
    descripcion TEXT NOT NULL,
    categoria TEXT NOT NULL,
    prioridad TEXT NOT NULL,
    estado TEXT NOT NULL DEFAULT 'Abierto',
    fecha_creacion BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS documentos (
    id BIGSERIAL PRIMARY KEY,
    usuario_id BIGINT NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    ticket_id BIGINT REFERENCES tickets(id) ON DELETE SET NULL,
    nombre TEXT NOT NULL,
    categoria TEXT NOT NULL,
    tipo_mime TEXT NOT NULL,
    ruta TEXT NOT NULL,
    tamano BIGINT NOT NULL,
    fecha_carga BIGINT NOT NULL
);

-- Tickets creados sin conexión: el teléfono genera id_cliente para que reenviar el mismo ticket no lo duplique.
ALTER TABLE tickets ADD COLUMN IF NOT EXISTS id_cliente TEXT;
CREATE UNIQUE INDEX IF NOT EXISTS tickets_usuario_id_cliente ON tickets (usuario_id, id_cliente);
