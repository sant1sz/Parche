package com.sant1sz.parche.dto;

import com.sant1sz.parche.model.EstadoLlamado;
import com.sant1sz.parche.model.EstadoPedido;
import com.sant1sz.parche.model.EstadoSesion;
import com.sant1sz.parche.model.MotivoLlamado;
import java.time.Instant;
import java.util.List;

/**
 * Lo que pide la mesa, visto por uno de sus comensales: cada persona con lo que está eligiendo
 * (carrito) y lo que ya pidió (pedidos con su estado). Montos en pesos colombianos.
 *
 * @param idYo      el comensal que pregunta
 * @param totalMesa lo ya pedido por todos (sin cancelados); los carritos no cuentan
 * @param miParte   si un pago ya cubre la parte de quien pregunta, y si el mesero lo confirmó
 * @param miLlamado su llamado al mesero activo, o el último atendido hace poco; null si no hay
 * @param segundosParaLlamar cuánto falta para poder llamar otra vez (después de cancelar); 0 si ya puede
 */
public record MesaComensalResponse(
        Long idSesion,
        EstadoSesion estado,
        Long idYo,
        boolean yoConfirmado,
        List<Persona> personas,
        long totalMesa,
        CuentaMesaResponse.EstadoParte miParte,
        MiLlamado miLlamado,
        int segundosParaLlamar) {

    /**
     * @param segundosParaRecordar en cuántos segundos puede tocar "Recordar al mesero" (0 si ya puede);
     *     null si alguien ya dijo "Voy" o el llamado terminó
     */
    public record MiLlamado(EstadoLlamado estado, MotivoLlamado motivo, Instant creadoEn, Integer segundosParaRecordar) {
    }

    /**
     * @param retirado      el mesero la quitó de la mesa; aparece solo si pidió algo que no se canceló
     * @param carrito       lo que está eligiendo; los precios son los vigentes del menú
     * @param totalCarrito  suma del carrito
     * @param totalPedido   lo que ya pidió (sin cancelados)
     * @param sinCelular    la agregó el mesero: no tiene celular en Parche
     */
    public record Persona(
            Long id,
            String nombre,
            int orden,
            boolean confirmado,
            boolean retirado,
            boolean sinCelular,
            List<Item> carrito,
            List<PedidoEnviado> pedidos,
            long totalCarrito,
            long totalPedido) {
    }

    /**
     * @param enEspera  la cocina todavía no lo ve: espera a que el mesero confirme a quien lo pidió
     * @param pedidoPor el nombre del mesero que lo pidió por la persona; null si lo pidió ella
     */
    public record PedidoEnviado(
            Long id, EstadoPedido estado, boolean enEspera, Instant creadoEn, List<Item> items, long total, String pedidoPor) {
    }

    /** @param disponible solo cuenta en el carrito: si el producto se agotó después de elegirlo */
    public record Item(
            Long id, Long idProducto, String nombre, long precioUnitario, int cantidad, String nota, long subtotal, boolean disponible) {
    }
}
