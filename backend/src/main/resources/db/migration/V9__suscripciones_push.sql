-- Notificaciones push (Web Push) del personal: una fila por dispositivo que activó las notificaciones.
--
-- El endpoint lo da el servicio de push del navegador (Google, Apple, Mozilla o Microsoft) y solo se
-- aceptan los de esa lista (PushService), para que el servidor nunca le haga peticiones a una dirección
-- que eligió otro. p256dh y auth son la clave pública del dispositivo y su secreto: con ellos se cifra
-- cada mensaje (RFC 8291), y el servicio de push nunca ve el contenido.
--
-- Una suscripción se borra cuando la persona sale de la app en ese dispositivo, cuando el servicio de
-- push dice que ya no existe (404 o 410), cuando lleva 30 días sin verse y cuando su usuario o su
-- negocio ya no están activos.

CREATE TABLE suscripcion_push (
    id         BIGSERIAL     PRIMARY KEY,
    id_negocio BIGINT        NOT NULL,
    id_usuario BIGINT        NOT NULL,
    endpoint   VARCHAR(1000) NOT NULL,
    p256dh     VARCHAR(100)  NOT NULL,
    auth       VARCHAR(50)   NOT NULL,
    creada_en  TIMESTAMPTZ   NOT NULL,
    vista_en   TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_suscripcion_push_endpoint UNIQUE (endpoint),
    -- El usuario y su negocio van juntos: una suscripción nunca queda en otro negocio.
    CONSTRAINT fk_suscripcion_push_usuario
        FOREIGN KEY (id_usuario, id_negocio) REFERENCES usuario (id, id_negocio) ON DELETE CASCADE,
    CONSTRAINT ck_suscripcion_push_endpoint CHECK (endpoint LIKE 'http%://%')
);

CREATE INDEX ix_suscripcion_push_negocio ON suscripcion_push (id_negocio, vista_en);
CREATE INDEX ix_suscripcion_push_usuario ON suscripcion_push (id_usuario, vista_en);

COMMENT ON TABLE suscripcion_push IS 'Dispositivos del personal que reciben notificaciones push';
COMMENT ON COLUMN suscripcion_push.endpoint IS 'Dirección del servicio de push del navegador para este dispositivo (solo servicios permitidos)';
COMMENT ON COLUMN suscripcion_push.p256dh IS 'Clave pública P-256 del dispositivo, en base64url (65 bytes sin comprimir)';
COMMENT ON COLUMN suscripcion_push.auth IS 'Secreto de autenticación del dispositivo, en base64url (16 bytes)';
COMMENT ON COLUMN suscripcion_push.vista_en IS 'La última vez que el dispositivo la confirmó; pasados 30 días se borra';
