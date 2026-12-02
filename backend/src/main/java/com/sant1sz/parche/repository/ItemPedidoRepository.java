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

    /** El carrito de un comensal: sus ítems sin pedido. */
    List<ItemPedido> findByIdComensalAndIdPedidoIsNullOrderByIdAsc(Long idComensal);

    Optional<ItemPedido> findByIdAndIdComensal(Long id, Long idComensal);

    /**
     * Lo que pidió cada comensal de estas sesiones (pedidos enviados y no cancelados), con el precio
     * fijado al pedir. Cada fila es {@code [idComensal, total en pesos]}.
     */
    @Query("""
            select i.idComensal, sum(i.precioUnitario * i.cantidad)
            from ItemPedido i, Pedido p
            where p.id = i.idPedido
              and p.estado <> com.sant1sz.parche.model.EstadoPedido.CANCELADO
              and i.idSesion in :sesiones
            group by i.idComensal""")
    List<Object[]> totalPedidoPorComensal(@Param("sesiones") Collection<Long> sesiones);
}
