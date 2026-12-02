package com.sant1sz.parche.exception;

/**
 * La persona no tiene un lugar válido en una mesa: no escaneó el QR, el mesero la retiró o la mesa
 * se cerró. Responde 401 con un código y un mensaje neutro para la interfaz.
 */
public class ComensalSinSesionException extends RuntimeException {

    public static final String SIN_MESA = "Escanea el código de tu mesa para entrar.";
    public static final String YA_NO_ESTAS = "Ya no estás en esta mesa. Si sigues aquí, vuelve a escanear el código.";
    public static final String MESA_CERRADA = "Esta mesa ya se cerró. ¡Gracias por venir!";
    public static final String MESA_INACTIVA =
            "Esta mesa estuvo mucho tiempo sin actividad. Vuelve a escanear el código para entrar.";

    private final String codigo;

    private ComensalSinSesionException(String codigo, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
    }

    public static ComensalSinSesionException sinMesa() {
        return new ComensalSinSesionException("COMENSAL_SIN_SESION", SIN_MESA);
    }

    /** Token inválido o persona retirada por el mesero: mismo código y mensaje neutro. */
    public static ComensalSinSesionException yaNoEstas() {
        return new ComensalSinSesionException("COMENSAL_SIN_SESION", YA_NO_ESTAS);
    }

    public static ComensalSinSesionException mesaCerrada() {
        return new ComensalSinSesionException("MESA_CERRADA", MESA_CERRADA);
    }

    /** La sesión quedó abandonada: se puede volver a entrar (se abrirá una nueva). */
    public static ComensalSinSesionException mesaInactiva() {
        return new ComensalSinSesionException("MESA_INACTIVA", MESA_INACTIVA);
    }

    public String getCodigo() {
        return codigo;
    }
}
