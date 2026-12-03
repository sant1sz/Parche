-- Fase 1, bloque 7: pantalla de cocina.
--
-- Cuando el mesero cancela un pedido que la cocina ya veía, el pedido queda en la pantalla de la
-- cocina, tachado, hasta que alguien toca "Entendido". Así la cancelación no se pierde aunque la
-- pantalla se recargue o haya varias pantallas en la cocina.

ALTER TABLE pedido
    ADD COLUMN cancelacion_vista_en TIMESTAMPTZ,
    ADD CONSTRAINT ck_pedido_cancelacion_vista CHECK (
        cancelacion_vista_en IS NULL OR (estado = 'CANCELADO' AND cancelacion_vista_en >= cancelado_en));

COMMENT ON COLUMN pedido.cancelacion_vista_en IS
    'Cuándo la cocina confirmó que vio la cancelación ("Entendido"). Solo en pedidos cancelados.';
