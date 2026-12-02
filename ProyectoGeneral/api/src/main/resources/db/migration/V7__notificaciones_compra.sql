CREATE TABLE notificaciones_compra (
    venta_id bigint PRIMARY KEY,
    numero_orden varchar(30) NOT NULL,
    destinatario varchar(255) NOT NULL,
    total numeric(10,2) NOT NULL,
    referencia_pago varchar(36) NOT NULL,
    estado varchar(12) NOT NULL DEFAULT 'PENDIENTE'
        CHECK (estado IN ('PENDIENTE', 'ENVIADO', 'FALLIDO')),
    request_id varchar(32),
    intentos integer NOT NULL DEFAULT 0,
    siguiente_intento timestamptz NOT NULL DEFAULT now(),
    enviado_en timestamptz
);

CREATE INDEX notificaciones_compra_pendientes ON notificaciones_compra (siguiente_intento, venta_id)
    WHERE estado = 'PENDIENTE';
