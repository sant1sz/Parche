-- Fase 1: pedido a la mesa.
-- Sesiones de mesa, comensales, carrito y pedidos, pagos (uno puede cubrir a varios comensales)
-- y los datos de Bre-B del negocio.
--
-- Igual que en V1, ninguna fila puede mezclar negocios. Además, todo lo que cuelga de una sesión
-- (comensales, ítems, pedidos, pagos) apunta a esa sesión con llaves foráneas compuestas, así que
-- tampoco se pueden mezclar mesas. La sesión fija el negocio: (id_sesion, id_negocio) → sesion_mesa.

-- ---------------------------------------------------------------------------------------------
-- Negocio: tema visual y Bre-B

ALTER TABLE negocio
    ADD COLUMN tema         VARCHAR(10)  NOT NULL DEFAULT 'noche',
    ADD COLUMN breb_llave   VARCHAR(100),
    ADD COLUMN breb_titular VARCHAR(120),
    ADD CONSTRAINT ck_negocio_tema CHECK (tema IN ('noche', 'dia'));

COMMENT ON COLUMN negocio.tema IS 'Tema visual del menú y la cocina (docs/diseno): noche o dia.';
COMMENT ON COLUMN negocio.breb_llave IS 'Llave de Bre-B que el negocio escribe. NULL si no tiene.';
COMMENT ON COLUMN negocio.breb_titular IS 'Titular de la llave, para que el cliente confirme a quién paga.';

-- Permiten llaves foráneas compuestas "del mismo negocio".
ALTER TABLE usuario  ADD CONSTRAINT uq_usuario_id_negocio  UNIQUE (id, id_negocio);
ALTER TABLE mesa     ADD CONSTRAINT uq_mesa_id_negocio     UNIQUE (id, id_negocio);
ALTER TABLE producto ADD CONSTRAINT uq_producto_id_negocio UNIQUE (id, id_negocio);

-- Imagen del QR de Bre-B que el negocio sube (el que le dio su banco). Va aparte para no leer
-- los bytes cada vez que se consulta un negocio.
CREATE TABLE qr_pago (
    id_negocio      BIGINT       PRIMARY KEY REFERENCES negocio (id),
    tipo_contenido  VARCHAR(30)  NOT NULL,
    contenido       BYTEA        NOT NULL,
    actualizado_en  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_qr_pago_tipo CHECK (tipo_contenido IN ('image/png', 'image/jpeg', 'image/webp')),
    CONSTRAINT ck_qr_pago_tamano CHECK (octet_length(contenido) BETWEEN 1 AND 1048576)
);

-- ---------------------------------------------------------------------------------------------
-- Sesión de mesa: la visita de un grupo. Solo una sesión no cerrada por mesa.

CREATE TABLE sesion_mesa (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_negocio        BIGINT       NOT NULL REFERENCES negocio (id),
    id_mesa           BIGINT       NOT NULL,
    estado            VARCHAR(20)  NOT NULL DEFAULT 'ABIERTA',
    abierta_en        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    cuenta_pedida_en  TIMESTAMPTZ,
    cerrada_en        TIMESTAMPTZ,
    cerrada_por       BIGINT,
    CONSTRAINT fk_sesion_mesa_mesa FOREIGN KEY (id_mesa, id_negocio) REFERENCES mesa (id, id_negocio),
    CONSTRAINT fk_sesion_mesa_cerrada_por FOREIGN KEY (cerrada_por, id_negocio) REFERENCES usuario (id, id_negocio),
    CONSTRAINT uq_sesion_mesa_id_negocio UNIQUE (id, id_negocio),
    CONSTRAINT ck_sesion_mesa_estado CHECK (estado IN ('ABIERTA', 'CUENTA_PEDIDA', 'CERRADA')),
    CONSTRAINT ck_sesion_mesa_cuenta_pedida CHECK (estado <> 'CUENTA_PEDIDA' OR cuenta_pedida_en IS NOT NULL),
    CONSTRAINT ck_sesion_mesa_cerrada CHECK (estado <> 'CERRADA' OR cerrada_en IS NOT NULL)
);

CREATE UNIQUE INDEX uq_sesion_mesa_una_activa_por_mesa ON sesion_mesa (id_mesa) WHERE estado <> 'CERRADA';
CREATE INDEX ix_sesion_mesa_negocio_estado ON sesion_mesa (id_negocio, estado);

-- ---------------------------------------------------------------------------------------------
-- Comensal: cada persona de la mesa. Anónimo en la fase 1: el navegador guarda un token y aquí
-- solo queda su hash SHA-256 (64 caracteres hexadecimales). "orden" define su color.

CREATE TABLE comensal (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_negocio  BIGINT       NOT NULL REFERENCES negocio (id),
    id_sesion   BIGINT       NOT NULL,
    nombre      VARCHAR(40)  NOT NULL,
    orden       SMALLINT     NOT NULL,
    token_hash  VARCHAR(64)  NOT NULL,
    creado_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_comensal_sesion FOREIGN KEY (id_sesion, id_negocio) REFERENCES sesion_mesa (id, id_negocio),
    CONSTRAINT uq_comensal_token_hash UNIQUE (token_hash),
    CONSTRAINT uq_comensal_sesion_orden UNIQUE (id_sesion, orden),
    CONSTRAINT uq_comensal_id_sesion UNIQUE (id, id_sesion),
    CONSTRAINT ck_comensal_orden CHECK (orden > 0),
    CONSTRAINT ck_comensal_nombre CHECK (length(btrim(nombre)) > 0),
    CONSTRAINT ck_comensal_token_hash CHECK (token_hash ~ '^[0-9a-f]{64}$')
);

COMMENT ON COLUMN comensal.orden IS '1, 2, 3... en orden de llegada. El color sale de aquí (docs/diseno: accent, comensal-2, comensal-3).';
COMMENT ON COLUMN comensal.token_hash IS 'SHA-256 en hexadecimal del token que guarda el navegador. El token nunca se guarda.';

-- ---------------------------------------------------------------------------------------------
-- Pedido: un envío a la cocina de un comensal.

CREATE TABLE pedido (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_negocio         BIGINT       NOT NULL REFERENCES negocio (id),
    id_sesion          BIGINT       NOT NULL,
    id_comensal        BIGINT       NOT NULL,
    estado             VARCHAR(20)  NOT NULL DEFAULT 'RECIBIDO',
    creado_en          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    en_preparacion_en  TIMESTAMPTZ,
    listo_en           TIMESTAMPTZ,
    entregado_en       TIMESTAMPTZ,
    cancelado_en       TIMESTAMPTZ,
    CONSTRAINT fk_pedido_sesion FOREIGN KEY (id_sesion, id_negocio) REFERENCES sesion_mesa (id, id_negocio),
    CONSTRAINT fk_pedido_comensal FOREIGN KEY (id_comensal, id_sesion) REFERENCES comensal (id, id_sesion),
    -- Un ítem solo entra en un pedido de su misma sesión y de su mismo comensal.
    CONSTRAINT uq_pedido_id_sesion_comensal UNIQUE (id, id_sesion, id_comensal),
    CONSTRAINT ck_pedido_estado CHECK (estado IN ('RECIBIDO', 'EN_PREPARACION', 'LISTO', 'ENTREGADO', 'CANCELADO')),
    CONSTRAINT ck_pedido_en_preparacion CHECK (estado <> 'EN_PREPARACION' OR en_preparacion_en IS NOT NULL),
    CONSTRAINT ck_pedido_listo CHECK (estado <> 'LISTO' OR listo_en IS NOT NULL),
    CONSTRAINT ck_pedido_entregado CHECK (estado <> 'ENTREGADO' OR entregado_en IS NOT NULL),
    CONSTRAINT ck_pedido_cancelado CHECK (estado <> 'CANCELADO' OR cancelado_en IS NOT NULL)
);

-- La pantalla de cocina lee los pedidos activos de su negocio, del más antiguo al más nuevo.
CREATE INDEX ix_pedido_cocina ON pedido (id_negocio, creado_en)
    WHERE estado IN ('RECIBIDO', 'EN_PREPARACION', 'LISTO');
CREATE INDEX ix_pedido_sesion ON pedido (id_sesion);

-- ---------------------------------------------------------------------------------------------
-- Ítem: producto elegido por un comensal. Con id_pedido NULL está en el carrito (la mesa lo ve
-- en vivo); al enviar se le asigna el pedido. Guarda nombre y precio del momento para que un
-- cambio del menú no altere lo pedido ni la cuenta.

CREATE TABLE item_pedido (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_negocio       BIGINT        NOT NULL REFERENCES negocio (id),
    id_sesion        BIGINT        NOT NULL,
    id_comensal      BIGINT        NOT NULL,
    id_producto      BIGINT        NOT NULL,
    id_pedido        BIGINT,
    nombre_producto  VARCHAR(120)  NOT NULL,
    precio_unitario  BIGINT        NOT NULL,
    cantidad         SMALLINT      NOT NULL,
    nota             VARCHAR(140),
    creado_en        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT fk_item_pedido_sesion FOREIGN KEY (id_sesion, id_negocio) REFERENCES sesion_mesa (id, id_negocio),
    CONSTRAINT fk_item_pedido_comensal FOREIGN KEY (id_comensal, id_sesion) REFERENCES comensal (id, id_sesion),
    CONSTRAINT fk_item_pedido_producto FOREIGN KEY (id_producto, id_negocio) REFERENCES producto (id, id_negocio),
    -- Con id_pedido NULL (carrito) no se verifica; al enviarse, el pedido tiene que ser del mismo comensal.
    CONSTRAINT fk_item_pedido_pedido FOREIGN KEY (id_pedido, id_sesion, id_comensal)
        REFERENCES pedido (id, id_sesion, id_comensal),
    CONSTRAINT ck_item_pedido_precio CHECK (precio_unitario >= 0),
    CONSTRAINT ck_item_pedido_cantidad CHECK (cantidad BETWEEN 1 AND 50)
);

CREATE INDEX ix_item_pedido_sesion ON item_pedido (id_sesion);
CREATE INDEX ix_item_pedido_pedido ON item_pedido (id_pedido);

-- ---------------------------------------------------------------------------------------------
-- Pago: lo paga un comensal (id_comensal_pagador) y puede cubrir a uno o varios comensales de
-- la misma sesión (pago_comensal): "cada uno lo suyo", "yo pago lo de ella" o "yo pago la mesa".
-- Un comensal solo puede quedar cubierto por un pago. Quien no consumió nada (o solo productos de
-- $0) no necesita pago: la mesa queda pagada cuando todo comensal con consumo mayor que cero está
-- cubierto. El comensal puede avisar "Ya pagué"
-- (AVISADO) y el mesero confirma (CONFIRMADO); en efectivo el mesero lo crea ya confirmado.

CREATE TABLE pago (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_negocio           BIGINT       NOT NULL REFERENCES negocio (id),
    id_sesion            BIGINT       NOT NULL,
    id_comensal_pagador  BIGINT       NOT NULL,
    monto                BIGINT       NOT NULL,
    propina              BIGINT       NOT NULL DEFAULT 0,
    metodo               VARCHAR(20)  NOT NULL,
    estado               VARCHAR(20)  NOT NULL,
    avisado_en           TIMESTAMPTZ,
    confirmado_en        TIMESTAMPTZ,
    confirmado_por       BIGINT,
    CONSTRAINT fk_pago_sesion FOREIGN KEY (id_sesion, id_negocio) REFERENCES sesion_mesa (id, id_negocio),
    CONSTRAINT fk_pago_pagador FOREIGN KEY (id_comensal_pagador, id_sesion) REFERENCES comensal (id, id_sesion),
    CONSTRAINT fk_pago_confirmado_por FOREIGN KEY (confirmado_por, id_negocio) REFERENCES usuario (id, id_negocio),
    CONSTRAINT uq_pago_id_sesion UNIQUE (id, id_sesion),
    CONSTRAINT ck_pago_monto CHECK (monto > 0),
    CONSTRAINT ck_pago_propina CHECK (propina >= 0),
    CONSTRAINT ck_pago_metodo CHECK (metodo IN ('BREB', 'EFECTIVO', 'TARJETA')),
    CONSTRAINT ck_pago_estado CHECK (estado IN ('AVISADO', 'CONFIRMADO')),
    CONSTRAINT ck_pago_avisado CHECK (estado <> 'AVISADO' OR avisado_en IS NOT NULL),
    CONSTRAINT ck_pago_confirmado CHECK (estado <> 'CONFIRMADO' OR (confirmado_en IS NOT NULL AND confirmado_por IS NOT NULL))
);

COMMENT ON COLUMN pago.monto IS 'Suma de lo consumido por los comensales que cubre, en pesos. No incluye la propina. Siempre mayor que cero: quien no consumió nada no necesita pago.';
COMMENT ON COLUMN pago.propina IS 'Propina voluntaria elegida por el cliente, en pesos. Nunca se suma sin que la elija.';

CREATE INDEX ix_pago_sesion ON pago (id_sesion);

CREATE TABLE pago_comensal (
    id_negocio   BIGINT  NOT NULL REFERENCES negocio (id),
    id_sesion    BIGINT  NOT NULL,
    id_pago      BIGINT  NOT NULL,
    id_comensal  BIGINT  NOT NULL,
    CONSTRAINT pk_pago_comensal PRIMARY KEY (id_pago, id_comensal),
    CONSTRAINT fk_pago_comensal_sesion FOREIGN KEY (id_sesion, id_negocio) REFERENCES sesion_mesa (id, id_negocio),
    CONSTRAINT fk_pago_comensal_pago FOREIGN KEY (id_pago, id_sesion) REFERENCES pago (id, id_sesion) ON DELETE CASCADE,
    CONSTRAINT fk_pago_comensal_comensal FOREIGN KEY (id_comensal, id_sesion) REFERENCES comensal (id, id_sesion),
    CONSTRAINT uq_pago_comensal_comensal UNIQUE (id_comensal)
);

COMMENT ON TABLE pago_comensal IS 'Comensales que cubre cada pago. Un comensal solo puede quedar cubierto por un pago.';
