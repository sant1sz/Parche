package com.sant1sz.parche.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Nombre con el que la persona entra a la mesa. Así la ven los demás. */
public record UnirseMesaRequest(
        @NotBlank(message = "Escribe tu nombre.")
        @Size(max = 40, message = "Tu nombre puede tener hasta 40 caracteres.")
        String nombre) {
}
