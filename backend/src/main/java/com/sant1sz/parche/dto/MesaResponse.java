package com.sant1sz.parche.dto;

/**
 * Lo que el cliente necesita saber al escanear el QR de una mesa. No incluye quién está en la mesa:
 * alguien con una foto del QR no debe ver esos nombres.
 *
 * @param cuentaPedida la mesa tiene una sesión con la cuenta ya pedida: se puede entrar, pero no pedir más.
 */
public record MesaResponse(Long id, int numero, boolean cuentaPedida, NegocioResumenResponse negocio) {
}
