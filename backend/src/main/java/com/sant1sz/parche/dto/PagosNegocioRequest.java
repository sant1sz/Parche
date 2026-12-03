package com.sant1sz.parche.dto;

import jakarta.validation.constraints.Size;

/** La llave de Bre-B del negocio y su titular. Vacíos o ausentes: el negocio no tiene. */
public record PagosNegocioRequest(
        @Size(max = 100, message = "La llave puede tener hasta 100 caracteres.")
        String llave,
        @Size(max = 120, message = "El titular puede tener hasta 120 caracteres.")
        String titular) {
}
