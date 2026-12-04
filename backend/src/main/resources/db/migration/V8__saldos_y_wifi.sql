-- Saldos pendientes y Wi-Fi del negocio (modo mesero, segunda parte).
--
-- Una sesión cerrada con consumo sin pagar o pagos por confirmar aparece en "Saldos pendientes" hasta
-- que se cobra todo o el dueño la da por perdida. Lo cobrado se calcula con los pagos de siempre; aquí
-- solo queda registrado quién la dio por perdida, cuándo y por cuánto.

ALTER TABLE sesion_mesa
    ADD COLUMN saldo_perdido_en    TIMESTAMPTZ,
    ADD COLUMN saldo_perdido_por   BIGINT,
    ADD COLUMN saldo_perdido_monto BIGINT,
    ADD CONSTRAINT fk_sesion_mesa_saldo_perdido_por
        FOREIGN KEY (saldo_perdido_por, id_negocio) REFERENCES usuario (id, id_negocio),
    -- Los tres van juntos, solo en una sesión cerrada y con un monto mayor que cero.
    ADD CONSTRAINT ck_sesion_mesa_saldo_perdido CHECK (
        (saldo_perdido_en IS NULL AND saldo_perdido_por IS NULL AND saldo_perdido_monto IS NULL)
        OR (saldo_perdido_en IS NOT NULL AND saldo_perdido_por IS NOT NULL AND saldo_perdido_monto > 0
            AND estado = 'CERRADA'));

COMMENT ON COLUMN sesion_mesa.saldo_perdido_en IS 'Cuándo el dueño dio por perdido lo que faltaba por cobrar de esta sesión cerrada';
COMMENT ON COLUMN sesion_mesa.saldo_perdido_por IS 'El dueño que lo dio por perdido';
COMMENT ON COLUMN sesion_mesa.saldo_perdido_monto IS 'Lo que faltaba por cobrar en ese momento, en pesos';

-- "Saldos pendientes" busca las sesiones cerradas de los últimos 30 días que nadie dio por perdidas.
CREATE INDEX ix_sesion_mesa_cerradas_sin_resolver ON sesion_mesa (id_negocio, cerrada_en)
    WHERE estado = 'CERRADA' AND saldo_perdido_en IS NULL;

-- Wi-Fi de invitados del negocio, para quien no tiene datos. Es la clave de la red de clientes, no una
-- credencial del sistema: se guarda en texto porque hay que mostrarla. Solo la reciben los comensales
-- confirmados de una sesión vigente y el personal del negocio; nunca va en un endpoint público.
ALTER TABLE negocio
    ADD COLUMN wifi_red   VARCHAR(32),
    ADD COLUMN wifi_clave VARCHAR(63),
    -- El nombre de una red Wi-Fi tiene hasta 32 bytes.
    ADD CONSTRAINT ck_negocio_wifi_red CHECK (wifi_red IS NULL OR octet_length(wifi_red) BETWEEN 1 AND 32),
    -- Sin clave es una red abierta. Con clave (WPA), de 8 a 63 caracteres, y siempre con una red.
    ADD CONSTRAINT ck_negocio_wifi_clave CHECK (
        wifi_clave IS NULL OR (wifi_red IS NOT NULL AND char_length(wifi_clave) BETWEEN 8 AND 63));

COMMENT ON COLUMN negocio.wifi_red IS 'Nombre de la red Wi-Fi para los clientes; NULL si no se configuró';
COMMENT ON COLUMN negocio.wifi_clave IS 'Clave de la red de clientes (no es una credencial del sistema); NULL si la red es abierta';
