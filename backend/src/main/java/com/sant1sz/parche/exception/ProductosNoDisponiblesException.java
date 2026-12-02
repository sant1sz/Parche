package com.sant1sz.parche.exception;

import java.util.List;

/**
 * Al pedir, algunos ítems del carrito son de productos que ya no están disponibles. Responde 409
 * (PRODUCTO_NO_DISPONIBLE) con la lista de esos ítems, para que la web los marque. No se envía nada
 * hasta que el comensal los quite: así no se pide algo incompleto sin darse cuenta.
 */
public class ProductosNoDisponiblesException extends RuntimeException {

    private final List<Long> idsItems;

    public ProductosNoDisponiblesException(List<Long> idsItems) {
        super(idsItems.size() == 1
                ? "Uno de los productos de tu pedido ya no está disponible. Quítalo para poder pedir."
                : "Algunos productos de tu pedido ya no están disponibles. Quítalos para poder pedir.");
        this.idsItems = List.copyOf(idsItems);
    }

    public List<Long> getIdsItems() {
        return idsItems;
    }
}
