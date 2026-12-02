package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.EstadoPedido;
import com.sant1sz.parche.model.Pedido;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    List<Pedido> findByIdSesionOrderByCreadoEnAscIdAsc(Long idSesion);

    List<Pedido> findByIdComensalAndEstado(Long idComensal, EstadoPedido estado);

    List<Pedido> findByIdSesionInAndEstado(Collection<Long> idsSesion, EstadoPedido estado);
}
