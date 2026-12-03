package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.EstadoPedido;
import com.sant1sz.parche.model.Pedido;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    List<Pedido> findByIdSesionOrderByCreadoEnAscIdAsc(Long idSesion);

    List<Pedido> findByIdComensalAndEstado(Long idComensal, EstadoPedido estado);

    List<Pedido> findByIdSesionInAndEstado(Collection<Long> idsSesion, EstadoPedido estado);

    /** Pedidos de estas sesiones en estos estados, en orden de llegada. */
    List<Pedido> findByIdSesionInAndEstadoInOrderByCreadoEnAscIdAsc(Collection<Long> idsSesion, Collection<EstadoPedido> estados);

    /**
     * Lo que ve la cocina de un negocio: pedidos de comensales confirmados en estos estados, más los
     * cancelados después de que la cocina ya los veía y cuya cancelación nadie ha marcado como vista.
     * Cada fila es {@code [Pedido, confirmadoEn del comensal]}.
     */
    @Query("""
            select p, c.confirmadoEn from Pedido p, Comensal c
            where c.id = p.idComensal and p.idNegocio = :idNegocio and c.confirmadoEn is not null
              and (p.estado in :activos
                   or (p.estado = com.sant1sz.parche.model.EstadoPedido.CANCELADO
                       and p.cancelacionVistaEn is null and p.canceladoEn >= c.confirmadoEn))
            """)
    List<Object[]> paraLaCocina(@Param("idNegocio") Long idNegocio, @Param("activos") Collection<EstadoPedido> activos);
}
