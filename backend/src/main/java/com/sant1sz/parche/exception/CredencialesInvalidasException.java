package com.sant1sz.parche.exception;

/**
 * Correo o contraseña incorrectos, o usuario inactivo. Siempre el mismo mensaje, para no revelar
 * qué correos existen. Responde 401.
 */
public class CredencialesInvalidasException extends RuntimeException {

    public static final String MENSAJE = "Correo o contraseña incorrectos.";

    public CredencialesInvalidasException() {
        super(MENSAJE);
    }
}
