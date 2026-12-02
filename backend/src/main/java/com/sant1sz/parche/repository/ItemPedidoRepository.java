package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.ItemPedido;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ItemPedidoRepository extends JpaRepository<ItemPedido, Long> {

    List<ItemPedido> findByIdSesionOrderByIdAsc(Long idSesion);

    /** El carrito de un comensal: sus ítems sin pedido. */
    List<ItemPedido> findByIdComensalAndIdPedidoIsNullOrderByIdAsc(Long idComensal);

    Optional<ItemPedido> findByIdAndIdComensal(Long id, Long idComensal);
}
