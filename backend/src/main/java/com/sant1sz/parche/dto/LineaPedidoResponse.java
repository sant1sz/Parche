package com.sant1sz.parche.dto;

import com.sant1sz.parche.model.ItemPedido;

/** Una línea de un pedido enviado, tal como la ve el personal: cantidad, producto y nota. Sin precio. */
public record LineaPedidoResponse(int cantidad, String producto, String nota) {

    public static LineaPedidoResponse de(ItemPedido item) {
        return new LineaPedidoResponse(item.getCantidad(), item.getNombreProducto(), item.getNota());
    }
}
