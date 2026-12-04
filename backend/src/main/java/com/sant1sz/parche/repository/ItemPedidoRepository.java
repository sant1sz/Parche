package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.ItemPedido;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ItemPedidoRepository extends JpaRepository<ItemPedido, Long> {

    List<ItemPedido> findByIdSesionOrderByIdAsc(Long idSesion);

    /** Los ítems ya enviados (con pedido) de estas sesiones, en orden. */
    List<ItemPedido> findByIdSesionInAndIdPedidoIsNotNullOrderByIdAsc(Collection<Long> idsSesion);

    /** El carrito de un comensal: sus ítems sin pedido. */
    List<ItemPedido> findByIdComensalAndIdPedidoIsNullOrderByIdAsc(Long idComensal);

    Optional<ItemPedido> findByIdAndIdComensal(Long id, Long idComensal);

    /**
     * Totales de cada comensal de estas sesiones del negocio. Cada fila es
     * {@code [idComensal, pedido, carrito]}, en pesos:
     * <ul>
     *   <li>pedido: lo enviado y no cancelado, con el precio fijado al pedir;</li>
     *   <li>carrito: lo que no ha enviado, con el precio vigente del producto (como lo ve el cliente).</li>
     * </ul>
     * Los joins también filtran por negocio: un pedido o un producto de otro negocio no se une (queda
     * en null) y su ítem no suma en ninguna columna. No debería existir; si existiera, no se mezcla.
     */
    @Query("""
            select i.idComensal,
                   coalesce(sum(case when p.estado <> com.sant1sz.parche.model.EstadoPedido.CANCELADO
                                     then i.precioUnitario * i.cantidad else 0 end), 0),
                   coalesce(sum(case when i.idPedido is null
                                     then coalesce(pr.precio, i.precioUnitario) * i.cantidad else 0 end), 0)
            from ItemPedido i
            left join Pedido p on p.id = i.idPedido and p.idNegocio = :idNegocio
            left join Producto pr on pr.id = i.idProducto and pr.idNegocio = :idNegocio
            where i.idNegocio = :idNegocio and i.idSesion in :sesiones
            group by i.idComensal""")
    List<Object[]> totalesPorComensal(@Param("idNegocio") Long idNegocio, @Param("sesiones") Collection<Long> sesiones);

    /** Las líneas de estos pedidos, en el orden en que se agregaron. */
    List<ItemPedido> findByIdPedidoInOrderByIdAsc(Collection<Long> idsPedido);
}
