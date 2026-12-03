package com.sant1sz.parche.exception;

/**
 * Ya hay demasiadas conexiones de tiempo real abiertas (de esta persona o en el servidor). Responde
 * 429: la web sigue con la actualización periódica y vuelve a intentar más tarde.
 */
public class DemasiadasConexionesException extends RuntimeException {

    public DemasiadasConexionesException() {
        super("Hay demasiadas pantallas abiertas en vivo. Esta se actualiza cada pocos segundos.");
    }
}
