package com.sant1sz.parche.exception;

/**
 * Un dato que pasó la validación del formato pero no sirve (por ejemplo, un nombre hecho solo de
 * espacios). Responde 400 con el mismo cuerpo que los errores de validación.
 */
public class DatoInvalidoException extends RuntimeException {

    private final String campo;

    public DatoInvalidoException(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    public String getCampo() {
        return campo;
    }
}
