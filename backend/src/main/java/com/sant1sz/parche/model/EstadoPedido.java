package com.sant1sz.parche.model;

/** Estado de un pedido en la cocina. Los valores coinciden con el CHECK de la tabla. */
public enum EstadoPedido {
    RECIBIDO,
    EN_PREPARACION,
    LISTO,
    ENTREGADO,
    CANCELADO
}
