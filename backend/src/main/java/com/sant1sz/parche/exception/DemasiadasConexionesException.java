package com.sant1sz.parche.exception;

import java.time.Duration;

/**
 * El servidor ya tiene demasiadas conexiones de tiempo real abiertas. Responde 429 con Retry-After:
 * la web sigue con la actualización periódica y vuelve a intentar más tarde.
 */
public class DemasiadasConexionesException extends RuntimeException {

    private final Duration reintentarEn;

    public DemasiadasConexionesException(Duration reintentarEn) {
        super("Hay demasiadas pantallas abiertas en vivo. Esta se actualiza cada pocos segundos.");
        this.reintentarEn = reintentarEn;
    }

    public Duration getReintentarEn() {
        return reintentarEn;
    }
}
