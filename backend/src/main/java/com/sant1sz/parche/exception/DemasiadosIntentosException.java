package com.sant1sz.parche.exception;

import java.time.Duration;

/** Demasiados intentos de ingreso fallidos seguidos. Responde 429 con Retry-After. */
public class DemasiadosIntentosException extends RuntimeException {

    public static final String MENSAJE = "Demasiados intentos. Espera unos minutos y vuelve a intentarlo.";

    private final Duration reintentarEn;

    public DemasiadosIntentosException(Duration reintentarEn) {
        super(MENSAJE);
        this.reintentarEn = reintentarEn;
    }

    public Duration getReintentarEn() {
        return reintentarEn;
    }
}
