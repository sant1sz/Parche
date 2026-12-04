-- Fase 1, bloque 8: llamar al mesero.
--
-- Un comensal llama al mesero con un motivo opcional. El mesero responde "Voy" (en camino) y después
-- "Atendido". El comensal puede cancelarlo ("Ya no lo necesito"); al quitar a la persona o al cerrar
-- la mesa, sus llamados activos se descartan. Se guarda el historial: sirve para medir cuánto tarda
-- el mesero en responder (reportes, fase 4).

CREATE TABLE llamado (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_negocio      BIGINT       NOT NULL REFERENCES negocio (id),
    id_sesion       BIGINT       NOT NULL,
    id_comensal     BIGINT       NOT NULL,
    motivo          VARCHAR(20),
    estado          VARCHAR(20)  NOT NULL,
    -- Si la persona estaba sin confirmar al llamar: esos llamados tienen límites por mesa (foto del QR).
    sin_confirmar   BOOLEAN      NOT NULL,
    creado_en       TIMESTAMPTZ  NOT NULL,
    recordado_en    TIMESTAMPTZ,
    en_camino_en    TIMESTAMPTZ,
    en_camino_por   BIGINT,
    terminado_en    TIMESTAMPTZ,
    atendido_por    BIGINT,
    CONSTRAINT fk_llamado_sesion FOREIGN KEY (id_sesion, id_negocio) REFERENCES sesion_mesa (id, id_negocio),
    CONSTRAINT fk_llamado_comensal FOREIGN KEY (id_comensal, id_sesion) REFERENCES comensal (id, id_sesion),
    CONSTRAINT fk_llamado_en_camino_por FOREIGN KEY (en_camino_por, id_negocio) REFERENCES usuario (id, id_negocio),
    CONSTRAINT fk_llamado_atendido_por FOREIGN KEY (atendido_por, id_negocio) REFERENCES usuario (id, id_negocio),
    CONSTRAINT ck_llamado_motivo CHECK (motivo IS NULL OR motivo IN ('PREGUNTA', 'CUBIERTOS', 'OTRO')),
    CONSTRAINT ck_llamado_estado CHECK (estado IN ('PENDIENTE', 'EN_CAMINO', 'ATENDIDO', 'CANCELADO', 'DESCARTADO')),
    CONSTRAINT ck_llamado_en_camino CHECK ((en_camino_en IS NULL) = (en_camino_por IS NULL)),
    CONSTRAINT ck_llamado_activo CHECK ((estado IN ('PENDIENTE', 'EN_CAMINO')) = (terminado_en IS NULL)),
    CONSTRAINT ck_llamado_pendiente CHECK (estado <> 'PENDIENTE' OR en_camino_en IS NULL),
    CONSTRAINT ck_llamado_atendido CHECK ((estado = 'ATENDIDO') = (atendido_por IS NOT NULL)),
    CONSTRAINT ck_llamado_fechas CHECK (
        (recordado_en IS NULL OR recordado_en >= creado_en)
        AND (en_camino_en IS NULL OR en_camino_en >= creado_en)
        AND (terminado_en IS NULL OR terminado_en >= creado_en))
);

COMMENT ON TABLE llamado IS 'Llamados de un comensal al mesero, con su historial (Voy, Atendido, cancelado o descartado).';

-- Un solo llamado activo por persona: tocar otra vez no crea otro.
CREATE UNIQUE INDEX uq_llamado_activo_por_comensal ON llamado (id_comensal) WHERE estado IN ('PENDIENTE', 'EN_CAMINO');

CREATE INDEX ix_llamado_sesion ON llamado (id_sesion);
