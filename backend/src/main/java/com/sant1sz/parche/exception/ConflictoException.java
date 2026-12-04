package com.sant1sz.parche.exception;

/** La operación no se puede hacer en el estado actual de los datos. Responde 409 con su código. */
public class ConflictoException extends RuntimeException {

    private final String codigo;

    public ConflictoException(String codigo, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
    }

    public static ConflictoException mesaLlena(int maximo) {
        return new ConflictoException("MESA_LLENA", "La mesa ya tiene " + maximo + " personas. Pide ayuda al personal.");
    }

    public static ConflictoException muchosPorConfirmar(int maximo) {
        return new ConflictoException("MESA_POR_CONFIRMAR",
                "Hay " + maximo + " personas esperando que el mesero las confirme. Pídele que confirme la mesa.");
    }

    public static ConflictoException montoDesactualizado(String nombre) {
        return new ConflictoException("MONTO_DESACTUALIZADO",
                "Lo de " + nombre + " cambió mientras mirabas. Revisa el aviso y vuelve a confirmar.");
    }

    public static ConflictoException estadoDesactualizado() {
        return new ConflictoException("ESTADO_DESACTUALIZADO",
                "Este pedido ya cambió en otra pantalla. Revisa cómo quedó.");
    }

    public static ConflictoException cuentaDesactualizada() {
        return new ConflictoException("CUENTA_DESACTUALIZADA",
                "La cuenta cambió mientras la mirabas. Revisa el total y vuelve a intentarlo.");
    }

    public static ConflictoException parteYaPagada(String nombre) {
        return new ConflictoException("PARTE_YA_PAGADA", "Alguien ya pagó la parte de " + nombre + ". Revisa la cuenta.");
    }

    /** Quien ya está cubierto por un pago no puede pedir más: su parte no se puede cobrar dos veces. */
    public static ConflictoException partePagada() {
        return new ConflictoException("PARTE_PAGADA",
                "Tu parte ya está paga. Para pedir algo más, habla con el mesero.");
    }

    public static ConflictoException pedidoPagado() {
        return new ConflictoException("PEDIDO_PAGADO", "Ese pedido ya está pago: no se puede cancelar.");
    }

    public static ConflictoException pagoYaConfirmado() {
        return new ConflictoException("PAGO_YA_CONFIRMADO", "Ese pago ya está confirmado.");
    }

    public static ConflictoException listaDesactualizada() {
        return new ConflictoException("LISTA_DESACTUALIZADA",
                "La mesa cambió mientras la mirabas. Revisa la lista y vuelve a confirmar.");
    }

    public static ConflictoException cuentaPedida() {
        return new ConflictoException("CUENTA_PEDIDA",
                "La cuenta ya se pidió. Si quieren pedir algo más, llama al mesero.");
    }

    public static ConflictoException carritoVacio() {
        return new ConflictoException("CARRITO_VACIO", "Tu carrito está vacío. Agrega algo del menú para pedir.");
    }

    public static ConflictoException carritoLleno(int maximo) {
        return new ConflictoException("CARRITO_LLENO",
                "Tu carrito ya tiene " + maximo + " productos distintos. Pide estos primero.");
    }

    public static ConflictoException productoNoDisponible() {
        return new ConflictoException("PRODUCTO_NO_DISPONIBLE", "Este producto ya no está disponible.");
    }

    /** Con una foto del QR no se pide la cuenta ni se avisan pagos: primero el mesero confirma a la persona. */
    public static ConflictoException sinConfirmar() {
        return new ConflictoException("SIN_CONFIRMAR",
                "Cuando el mesero te confirme en la mesa, podrás pedir la cuenta y pagar.");
    }

    public static ConflictoException mesaCerrada() {
        return new ConflictoException("MESA_CERRADA", "La mesa ya está cerrada.");
    }

    public String getCodigo() {
        return codigo;
    }
}
