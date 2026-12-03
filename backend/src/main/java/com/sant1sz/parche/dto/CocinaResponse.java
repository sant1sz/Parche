package com.sant1sz.parche.dto;

import com.sant1sz.parche.model.EstadoPedido;
import java.time.Instant;
import java.util.List;

/**
 * La pantalla de la cocina: lo que hay que preparar, agrupado por mesa, y lo que está listo para
 * llevar. Sin nombres de comensales ni montos: la cocina solo necesita la mesa, qué hacer y la nota.
 *
 * @param mesas  mesas con pedidos por preparar (o cancelaciones sin ver), de la que espera hace más
 *               tiempo a la más reciente
 * @param listos pedidos listos para llevar, del que está listo hace más tiempo al más reciente
 */
public record CocinaResponse(List<Mesa> mesas, List<Pedido> listos) {

    /** {@code pedidos}: en el orden en que se volvieron visibles para la cocina. */
    public record Mesa(Long idSesion, int numero, List<Pedido> pedidos) {
    }

    /**
     * @param visibleDesde cuándo lo vio la cocina por primera vez: al enviarlo o, si su comensal todavía
     *                     no estaba confirmado, al confirmarlo
     * @param cancelado    lo canceló el mesero después de que la cocina lo veía; queda hasta "Entendido"
     */
    public record Pedido(
            Long id,
            Long idSesion,
            int numeroMesa,
            EstadoPedido estado,
            Instant visibleDesde,
            Instant listoEn,
            boolean cancelado,
            List<LineaPedidoResponse> lineas) {
    }
}
