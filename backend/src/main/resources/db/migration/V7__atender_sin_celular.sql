-- Fase 1, modo mesero: atender a quien no tiene celular.
--
-- El mesero puede abrir una mesa sin que nadie escanee, agregar a una persona con su nombre (queda
-- confirmada y no tiene token: no tiene un navegador que lo guarde) y pedir por cualquier persona
-- confirmada de la mesa. Se guarda quién lo hizo, para mostrar "Lo pidió Andrés" en el celular de la
-- persona y para los reportes (fase 4).

ALTER TABLE comensal
    ALTER COLUMN token_hash DROP NOT NULL,
    ADD COLUMN agregado_por BIGINT,
    ADD CONSTRAINT fk_comensal_agregado_por FOREIGN KEY (agregado_por, id_negocio) REFERENCES usuario (id, id_negocio),
    -- Entró con su celular (tiene token) o la agregó el mesero (no tiene): siempre uno de los dos.
    ADD CONSTRAINT ck_comensal_token_o_agregado CHECK ((token_hash IS NULL) = (agregado_por IS NOT NULL)),
    -- A quien agrega el mesero ya lo vio en la mesa: nace confirmada.
    ADD CONSTRAINT ck_comensal_agregado_confirmado CHECK (agregado_por IS NULL OR confirmado_en IS NOT NULL);

COMMENT ON COLUMN comensal.token_hash IS 'SHA-256 en hexadecimal del token que guarda el navegador. El token nunca se guarda. Nulo si la agregó el mesero.';
COMMENT ON COLUMN comensal.agregado_por IS 'El mesero que la agregó a la mesa (no tiene celular). Nulo si entró escaneando.';

ALTER TABLE pedido
    ADD COLUMN pedido_por BIGINT,
    ADD CONSTRAINT fk_pedido_pedido_por FOREIGN KEY (pedido_por, id_negocio) REFERENCES usuario (id, id_negocio);

COMMENT ON COLUMN pedido.pedido_por IS 'El mesero que hizo el pedido por la persona. Nulo si lo hizo ella desde su celular.';

ALTER TABLE sesion_mesa
    ADD COLUMN abierta_por BIGINT,
    ADD CONSTRAINT fk_sesion_mesa_abierta_por FOREIGN KEY (abierta_por, id_negocio) REFERENCES usuario (id, id_negocio);

COMMENT ON COLUMN sesion_mesa.abierta_por IS 'El mesero que abrió la mesa sin escaneo. Nulo si la abrió el primero en escanear.';
