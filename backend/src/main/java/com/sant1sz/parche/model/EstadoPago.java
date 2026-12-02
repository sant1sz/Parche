package com.sant1sz.parche.model;

/**
 * Estado de un pago. Los valores coinciden con el CHECK de la tabla.
 * AVISADO: el comensal dijo que ya pagó. CONFIRMADO: el mesero lo confirmó.
 */
public enum EstadoPago {
    AVISADO,
    CONFIRMADO
}
