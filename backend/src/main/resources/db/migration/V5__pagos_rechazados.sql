-- Fase 1, bloque 9: cuenta dividida y pago.
--
-- La app no puede verificar una transferencia: el comensal avisa que pagó y el mesero confirma. Si
-- el dinero no llegó ("No llegó"), el pago se borra para que esas partes vuelvan a "Sin pagar"
-- (pago_comensal no admite a la misma persona en dos pagos). Aquí queda el historial: quién avisó,
-- a quiénes cubría, el monto, el método, cuándo y qué mesero lo rechazó.

CREATE TABLE pago_rechazado (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_negocio           BIGINT       NOT NULL REFERENCES negocio (id),
    id_sesion            BIGINT       NOT NULL,
    id_comensal_pagador  BIGINT       NOT NULL,
    monto                BIGINT       NOT NULL,
    propina              BIGINT       NOT NULL DEFAULT 0,
    metodo               VARCHAR(20)  NOT NULL,
    avisado_en           TIMESTAMPTZ  NOT NULL,
    rechazado_en         TIMESTAMPTZ  NOT NULL,
    rechazado_por        BIGINT       NOT NULL,
    CONSTRAINT fk_pago_rechazado_sesion FOREIGN KEY (id_sesion, id_negocio) REFERENCES sesion_mesa (id, id_negocio),
    CONSTRAINT fk_pago_rechazado_pagador FOREIGN KEY (id_comensal_pagador, id_sesion) REFERENCES comensal (id, id_sesion),
    CONSTRAINT fk_pago_rechazado_por FOREIGN KEY (rechazado_por, id_negocio) REFERENCES usuario (id, id_negocio),
    CONSTRAINT uq_pago_rechazado_id_sesion UNIQUE (id, id_sesion),
    CONSTRAINT ck_pago_rechazado_monto CHECK (monto > 0),
    CONSTRAINT ck_pago_rechazado_propina CHECK (propina >= 0),
    CONSTRAINT ck_pago_rechazado_metodo CHECK (metodo IN ('BREB', 'EFECTIVO', 'TARJETA')),
    CONSTRAINT ck_pago_rechazado_fechas CHECK (rechazado_en >= avisado_en)
);

COMMENT ON TABLE pago_rechazado IS 'Pagos avisados por un comensal que el mesero marcó como "No llegó". Solo historial: no cubren a nadie.';

CREATE INDEX ix_pago_rechazado_sesion ON pago_rechazado (id_sesion);

CREATE TABLE pago_rechazado_comensal (
    id_negocio          BIGINT  NOT NULL REFERENCES negocio (id),
    id_sesion           BIGINT  NOT NULL,
    id_pago_rechazado   BIGINT  NOT NULL,
    id_comensal         BIGINT  NOT NULL,
    CONSTRAINT pk_pago_rechazado_comensal PRIMARY KEY (id_pago_rechazado, id_comensal),
    CONSTRAINT fk_pago_rechazado_comensal_sesion FOREIGN KEY (id_sesion, id_negocio) REFERENCES sesion_mesa (id, id_negocio),
    CONSTRAINT fk_pago_rechazado_comensal_pago FOREIGN KEY (id_pago_rechazado, id_sesion)
        REFERENCES pago_rechazado (id, id_sesion) ON DELETE CASCADE,
    CONSTRAINT fk_pago_rechazado_comensal_comensal FOREIGN KEY (id_comensal, id_sesion) REFERENCES comensal (id, id_sesion)
);

COMMENT ON TABLE pago_rechazado_comensal IS 'Comensales que cubría cada pago rechazado.';
