package com.sant1sz.parche.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Quitar a alguien de la mesa, con lo que el mesero vio en el aviso: el monto de sus pedidos, el de
 * su carrito y si estaba confirmada (de eso depende si sus pedidos siguen o se cancelan). Si algo de
 * eso cambió mientras tanto, no se quita sin que el mesero vea el aviso nuevo.
 */
public record RetirarComensalRequest(
        @NotNull(message = "Falta el monto que viste.")
        @PositiveOrZero(message = "El monto no puede ser negativo.")
        Long totalPedido,
        @NotNull(message = "Falta el monto del carrito que viste.")
        @PositiveOrZero(message = "El monto no puede ser negativo.")
        Long totalCarrito,
        @NotNull(message = "Falta si estaba confirmada.")
        Boolean confirmado) {
}
