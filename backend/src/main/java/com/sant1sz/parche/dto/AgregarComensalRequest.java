package com.sant1sz.parche.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** El mesero agrega a la mesa a alguien sin celular, con su nombre. */
public record AgregarComensalRequest(
        @NotBlank(message = "Escribe el nombre.")
        // Tope del texto recibido; el límite de 40 caracteres se aplica después de quitar los espacios
        // de sobra (MesaService.limpiarNombre), igual que al entrar escaneando.
        @Size(max = 200, message = "El nombre puede tener hasta 40 caracteres.")
        String nombre) {
}
