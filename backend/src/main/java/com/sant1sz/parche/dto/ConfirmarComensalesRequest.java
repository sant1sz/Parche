package com.sant1sz.parche.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Comensales que el mesero confirma: los que tiene en pantalla. Si alguien entró a la mesa mientras
 * tanto, no queda confirmado sin que el mesero lo vea.
 */
public record ConfirmarComensalesRequest(
        @NotEmpty(message = "Indica a quién confirmas.")
        List<@NotNull(message = "Falta el comensal.") Long> comensales) {
}
