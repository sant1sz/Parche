package com.sant1sz.parche.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** El dispositivo que deja de recibir notificaciones (al desactivarlas o al salir de la app). */
public record EndpointPushRequest(@NotBlank @Size(max = 1000) String endpoint) {
}
