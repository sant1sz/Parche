-- Fase 1, bloque 4: confirmación de comensales por el mesero y actividad de las sesiones.
--
-- Protección contra pedidos hechos desde fuera del local con una foto del QR: cada comensal nace
-- sin confirmar y sus pedidos no llegan a la cocina hasta que un mesero lo confirma. El mesero
-- también puede retirarlo ("no está en la mesa"): su token deja de valer.
--
-- Sesiones abandonadas: al escanear una mesa, si su sesión lleva mucho tiempo sin actividad, se
-- cierra sola (motivo INACTIVIDAD) y se abre una nueva.

-- ---------------------------------------------------------------------------------------------
-- Comensal: confirmado o retirado por un mesero del mismo negocio

ALTER TABLE comensal
    ADD COLUMN confirmado_en  TIMESTAMPTZ,
    ADD COLUMN confirmado_por BIGINT,
    ADD COLUMN retirado_en    TIMESTAMPTZ,
    ADD COLUMN retirado_por   BIGINT,
    ADD CONSTRAINT fk_comensal_confirmado_por FOREIGN KEY (confirmado_por, id_negocio) REFERENCES usuario (id, id_negocio),
    ADD CONSTRAINT fk_comensal_retirado_por FOREIGN KEY (retirado_por, id_negocio) REFERENCES usuario (id, id_negocio),
    ADD CONSTRAINT ck_comensal_confirmado CHECK ((confirmado_en IS NULL) = (confirmado_por IS NULL)),
    ADD CONSTRAINT ck_comensal_retirado CHECK ((retirado_en IS NULL) = (retirado_por IS NULL));

COMMENT ON COLUMN comensal.confirmado_en IS 'Cuándo un mesero confirmó que la persona está en la mesa. Sin confirmar, sus pedidos no llegan a la cocina.';
COMMENT ON COLUMN comensal.retirado_en IS 'Cuándo un mesero lo quitó de la mesa ("no está en la mesa"). Su token deja de valer.';

-- ---------------------------------------------------------------------------------------------
-- Sesión: última actividad y motivo del cierre

ALTER TABLE sesion_mesa
    ADD COLUMN ultima_actividad_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN motivo_cierre       VARCHAR(20),
    ADD CONSTRAINT ck_sesion_mesa_motivo_cierre CHECK (motivo_cierre IN ('MESERO', 'INACTIVIDAD')),
    ADD CONSTRAINT ck_sesion_mesa_cerrada_con_motivo CHECK (estado <> 'CERRADA' OR motivo_cierre IS NOT NULL);

COMMENT ON COLUMN sesion_mesa.ultima_actividad_en IS 'Último ingreso de un comensal o último cambio en un carrito o pedido de la sesión.';
COMMENT ON COLUMN sesion_mesa.motivo_cierre IS 'MESERO: la cerró una persona del personal. INACTIVIDAD: se cerró sola al escanear la mesa.';

CREATE INDEX ix_comensal_sesion ON comensal (id_sesion);
