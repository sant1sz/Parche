package com.sant1sz.parche.dto;

import com.sant1sz.parche.model.EstadoLlamado;
import com.sant1sz.parche.model.EstadoPedido;
import com.sant1sz.parche.model.EstadoSesion;
import com.sant1sz.parche.model.MotivoLlamado;
import java.time.Instant;
import java.util.List;

/**
 * Una mesa con su sesión activa, vista por el personal.
 *
 * @param revisar     lleva más de 2 horas sin actividad: el mesero debería revisar si sigue ocupada
 * @param porConfirmar cuántos comensales esperan que el mesero confirme que están en la mesa
 * @param pedidosPorConfirmar pedidos que la cocina todavía no ve porque su comensal está sin confirmar
 * @param comensales  quienes están en la mesa (sin los retirados), en orden de llegada
 * @param cuenta      lo consumido, lo pagado y los pagos de la mesa
 * @param llamados    los llamados al mesero sin resolver, del más antiguo al más nuevo
 * @param pedidos     los que la cocina ve y todavía no se entregaron (recibidos, en preparación o
 *                    listos), en orden de llegada
 */
public record MesaPersonalResponse(
        Long idSesion,
        int numeroMesa,
        EstadoSesion estado,
        Instant abiertaEn,
        Instant ultimaActividadEn,
        boolean revisar,
        int porConfirmar,
        int pedidosPorConfirmar,
        List<Comensal> comensales,
        List<PedidoEnCocina> pedidos,
        CuentaMesaResponse cuenta,
        List<Llamado> llamados) {

    /**
     * @param sinConfirmar quien llama todavía no está confirmado en la mesa
     * @param motivo       null si no eligió ninguno
     * @param recordadoEn  la última vez que tocó "Recordar al mesero" (suena otra vez); null si nunca
     * @param enCaminoPor  el nombre de quien tocó "Voy"; null si nadie
     */
    public record Llamado(
            Long id,
            Long idComensal,
            String comensal,
            boolean sinConfirmar,
            MotivoLlamado motivo,
            EstadoLlamado estado,
            Instant creadoEn,
            Instant recordadoEn,
            String enCaminoPor) {
    }

    /** {@code comensal}: quién lo pidió (para el mesero; la cocina no ve nombres). */
    public record PedidoEnCocina(
            Long id, EstadoPedido estado, Long idComensal, String comensal, List<LineaPedidoResponse> lineas) {
    }

    /**
     * @param totalPedido  lo que ya pidió (pedidos enviados, sin cancelados), en pesos. El mesero lo ve
     *                     antes de quitarla: si estaba confirmada, sigue en la cuenta de la mesa.
     * @param totalCarrito lo que tiene en el carrito sin enviar, en pesos: si la quitan, se descarta
     * @param sinCelular   la agregó el mesero: no tiene celular en Parche y el mesero pide por ella
     */
    public record Comensal(
            Long id, String nombre, int orden, boolean confirmado, long totalPedido, long totalCarrito, boolean sinCelular) {
    }
}
