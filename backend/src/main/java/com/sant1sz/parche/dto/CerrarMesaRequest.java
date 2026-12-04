package com.sant1sz.parche.dto;

/** Cerrar la mesa. {@code forzar}: cerrarla aunque tenga consumo sin pagar, pagos por confirmar o pedidos sin entregar. */
public record CerrarMesaRequest(Boolean forzar) {
}
