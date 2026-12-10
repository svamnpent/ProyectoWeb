ALTER TABLE ventas ADD COLUMN referencia_pago varchar(36) UNIQUE;

CREATE TABLE checkout_intentos (
    usuario_id bigint NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    clave uuid NOT NULL,
    huella text NOT NULL,
    venta_id bigint UNIQUE REFERENCES ventas(id) ON DELETE SET NULL,
    PRIMARY KEY (usuario_id, clave)
);
