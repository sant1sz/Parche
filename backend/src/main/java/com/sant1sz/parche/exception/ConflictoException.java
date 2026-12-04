package com.sant1sz.parche.exception;

import java.util.List;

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

    /** El mismo límite, dicho al mesero ("Agregar persona" o una parte aparte). */
    public static ConflictoException mesaLlenaParaElMesero(int maximo) {
        return new ConflictoException("MESA_LLENA", "La mesa ya tiene " + maximo + " personas.");
    }

    public static ConflictoException mesaAbierta(int numero) {
        return new ConflictoException("MESA_ABIERTA", "La mesa " + numero + " sigue abierta. Su cuenta está en la vista de mesas.");
    }

    public static ConflictoException sinSaldo() {
        return new ConflictoException("SIN_SALDO", "Esta mesa ya no tiene nada por cobrar.");
    }

    /** Registrar un pago en un saldo que el dueño ya dio por perdido. */
    public static ConflictoException saldoPerdido() {
        return new ConflictoException("SALDO_PERDIDO", "El dueño dio este saldo por perdido: ya no se cobra aquí.");
    }

    public static ConflictoException saldoConPagosPorConfirmar() {
        return new ConflictoException("SALDO_CON_PAGOS_POR_CONFIRMAR",
                "Primero confirma o marca \"No llegó\" en los pagos por confirmar.");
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
                "Ya pagaste tu parte. Para pedir algo más, llama al mesero.");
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

    // Modo mesero: los mensajes son para el mesero, no para la persona de la mesa.

    public static ConflictoException mesaOcupada(int numero) {
        return new ConflictoException("MESA_OCUPADA", "La mesa " + numero + " ya está abierta.");
    }

    public static ConflictoException sinConfirmarParaPedir(String nombre) {
        return new ConflictoException("SIN_CONFIRMAR", "Confirma a " + nombre + " para pedir por ella.");
    }

    public static ConflictoException partePagadaDe(String nombre) {
        return new ConflictoException("PARTE_PAGADA",
                "La parte de " + nombre + " ya tiene un pago. Lo nuevo va a una parte aparte: revisa el pedido y envíalo otra vez.");
    }

    public static ConflictoException cuentaPedidaEnLaMesa() {
        return new ConflictoException("CUENTA_PEDIDA", "La cuenta de esta mesa ya se pidió. Reábrela para pedir más.");
    }

    public static ConflictoException agotados(List<String> nombres) {
        return new ConflictoException("PRODUCTO_NO_DISPONIBLE", nombres.size() == 1
                ? "Se agotó: " + nombres.get(0) + ". Quítalo para poder pedir."
                : "Se agotaron: " + String.join(", ", nombres) + ". Quítalos para poder pedir.");
    }

    public static ConflictoException productoNoDisponible() {
        return new ConflictoException("PRODUCTO_NO_DISPONIBLE", "Este producto ya no está disponible.");
    }

    /** Con una foto del QR no se pide la cuenta ni se avisan pagos: primero el mesero confirma a la persona. */
    public static ConflictoException sinConfirmar() {
        return new ConflictoException("SIN_CONFIRMAR",
                "Cuando el mesero te confirme en la mesa, podrás pedir la cuenta y pagar.");
    }

    /** Límite por mesa de los llamados de personas sin confirmar (con una foto del QR no se llama sin fin). */
    public static ConflictoException llamadosSinConfirmar() {
        return new ConflictoException("LLAMADOS_POR_CONFIRMAR", "El mesero ya tiene llamados de esta mesa. Espera a que llegue.");
    }

    public static ConflictoException llamadoReciente() {
        return new ConflictoException("LLAMADO_RECIENTE", "Acabas de llamar al mesero. Espera unos segundos para volver a llamarlo.");
    }

    public static ConflictoException sinLlamado() {
        return new ConflictoException("SIN_LLAMADO", "No tienes un llamado activo.");
    }

    public static ConflictoException recordarPronto() {
        return new ConflictoException("RECORDAR_PRONTO", "Le avisamos al mesero hace poco. Podrás recordarle en unos minutos.");
    }

    /** Para el comensal: ya no hace falta recordar. */
    public static ConflictoException meseroEnCamino() {
        return new ConflictoException("LLAMADO_EN_CAMINO", "El mesero ya viene en camino.");
    }

    /** Para el mesero: otro ya tocó "Voy". */
    public static ConflictoException yaVa(String nombre) {
        return new ConflictoException("LLAMADO_EN_CAMINO", "Ya va " + nombre + " a esa mesa.");
    }

    public static ConflictoException llamadoTerminado() {
        return new ConflictoException("LLAMADO_TERMINADO",
                "Ese llamado ya terminó: la persona lo canceló, la quitaron o se cerró la mesa.");
    }

    public static ConflictoException mesaCerrada() {
        return new ConflictoException("MESA_CERRADA", "La mesa ya está cerrada.");
    }

    public String getCodigo() {
        return codigo;
    }
}
