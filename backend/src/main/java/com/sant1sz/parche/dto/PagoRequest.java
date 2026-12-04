package com.sant1sz.parche.dto;

import com.sant1sz.parche.model.MetodoPago;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;

/**
 * Pagar unas partes de la cuenta (la propia, la de otros o ambas).
 *
 * @param comensales las partes que cubre este pago
 * @param montoVisto la suma que la persona vio en pantalla: si la cuenta cambió, no se paga a ciegas
 * @param propina    voluntaria, en pesos enteros; 0 si no eligió ninguna
 */
public record PagoRequest(
        @NotEmpty(message = "Elige qué partes vas a pagar.")
        List<@NotNull(message = "Falta la persona.") Long> comensales,
        @NotNull(message = "Falta el monto que viste.")
        @PositiveOrZero(message = "El monto no puede ser negativo.")
        Long montoVisto,
        @NotNull(message = "Falta la propina (0 si no hay).")
        @PositiveOrZero(message = "La propina no puede ser negativa.")
        Long propina,
        @NotNull(message = "Elige cómo vas a pagar.")
        MetodoPago metodo) {
}
