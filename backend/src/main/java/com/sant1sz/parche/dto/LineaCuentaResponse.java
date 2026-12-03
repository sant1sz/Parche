package com.sant1sz.parche.dto;

/** Una línea de la cuenta: cantidad, producto y lo que cuesta (precio fijado al pedir), en pesos. */
public record LineaCuentaResponse(int cantidad, String producto, long subtotal) {
}
