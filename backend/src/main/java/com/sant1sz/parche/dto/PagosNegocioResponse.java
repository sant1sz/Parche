package com.sant1sz.parche.dto;

import java.time.Instant;

/** Cómo cobra el negocio por Bre-B, para el dueño. {@code demo}: los datos de un negocio demo son de ejemplo. */
public record PagosNegocioResponse(String llave, String titular, boolean tieneQr, Instant qrActualizadoEn, boolean demo) {
}
