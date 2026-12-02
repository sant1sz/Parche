package com.sant1sz.parche.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Cambiar la cantidad o la nota de un ítem del carrito propio. */
public record CambiarItemRequest(
        @NotNull(message = "Falta la cantidad.")
        @Min(value = 1, message = "La cantidad mínima es 1.")
        @Max(value = 50, message = "Puedes pedir hasta 50 de un mismo producto.")
        Integer cantidad,
        // Tope de lo que se recibe, antes de limpiar los espacios. El límite real (140, ya limpia) lo
        // aplica PedidosComensalService.limpiarNota; el mensaje es el mismo para no confundir.
        @Size(max = 300, message = "La nota puede tener hasta 140 caracteres.")
        String nota) {
}
