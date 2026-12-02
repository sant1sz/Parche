package com.sant1sz.parche.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Datos para ingresar como personal del negocio. */
public record IngresoRequest(
        @NotBlank(message = "Escribe tu correo.")
        @Email(message = "Escribe un correo válido.")
        @Size(max = 254, message = "El correo es demasiado largo.")
        String correo,
        @NotBlank(message = "Escribe tu contraseña.")
        @Size(max = 128, message = "La contraseña es demasiado larga.")
        String contrasena) {

    @Override
    public String toString() {
        // Nunca dejar la contraseña en un log.
        return "IngresoRequest[correo=" + correo + ", contrasena=***]";
    }
}
