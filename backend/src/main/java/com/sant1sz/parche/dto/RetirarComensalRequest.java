package com.sant1sz.parche.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Quitar a alguien de la mesa. {@code totalPedido} es el monto que el mesero vio en el aviso: si la
 * persona pidió algo más mientras tanto, no se quita sin que el mesero vea el monto nuevo.
 */
public record RetirarComensalRequest(
        @NotNull(message = "Falta el monto que viste.")
        @PositiveOrZero(message = "El monto no puede ser negativo.")
        Long totalPedido) {
}
