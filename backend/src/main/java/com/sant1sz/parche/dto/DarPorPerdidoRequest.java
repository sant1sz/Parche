package com.sant1sz.parche.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** "Dar por perdido", con lo que faltaba según vio el dueño. Si cambió, el servidor responde 409. */
public record DarPorPerdidoRequest(
        @NotNull(message = "Falta el monto.")
        @Positive(message = "El monto tiene que ser mayor que cero.")
        Long montoVisto) {
}
