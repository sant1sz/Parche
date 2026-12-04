package com.sant1sz.parche.dto;

import java.time.Instant;

/**
 * Una sesión cerrada con plata pendiente, para "Saldos pendientes" en la vista del mesero.
 *
 * @param cuenta la misma cuenta que se ve en una mesa abierta: partes, pagos por confirmar y lo que falta
 */
public record SaldoPendienteResponse(Long idSesion, int numeroMesa, Instant abiertaEn, Instant cerradaEn, CuentaMesaResponse cuenta) {
}
