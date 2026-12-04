package com.sant1sz.parche.exception;

import java.util.List;

/**
 * La mesa tiene algo pendiente y el mesero no confirmó que quiere cerrarla igual. Responde 409
 * (CIERRE_CON_PENDIENTES) con la lista: consumo sin pagar, pagos por confirmar y pedidos sin entregar.
 */
public class CierreConPendientesException extends RuntimeException {

    /** Una parte sin pagar: de quién y cuánto. */
    public record SinPagar(String nombre, long monto) {
    }

    private final List<SinPagar> sinPagar;
    private final int pagosPorConfirmar;
    private final int pedidosSinEntregar;

    public CierreConPendientesException(List<SinPagar> sinPagar, int pagosPorConfirmar, int pedidosSinEntregar) {
        this("La mesa tiene cosas pendientes. Revísalas o ciérrala de todos modos.", sinPagar, pagosPorConfirmar, pedidosSinEntregar);
    }

    protected CierreConPendientesException(String mensaje, List<SinPagar> sinPagar, int pagosPorConfirmar, int pedidosSinEntregar) {
        super(mensaje);
        this.sinPagar = List.copyOf(sinPagar);
        this.pagosPorConfirmar = pagosPorConfirmar;
        this.pedidosSinEntregar = pedidosSinEntregar;
    }

    public List<SinPagar> getSinPagar() {
        return sinPagar;
    }

    public int getPagosPorConfirmar() {
        return pagosPorConfirmar;
    }

    public int getPedidosSinEntregar() {
        return pedidosSinEntregar;
    }
}
