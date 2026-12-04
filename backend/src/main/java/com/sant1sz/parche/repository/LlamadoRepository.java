package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.EstadoLlamado;
import com.sant1sz.parche.model.Llamado;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LlamadoRepository extends JpaRepository<Llamado, Long> {

    /** El último llamado de la persona (activo o no): su estado se muestra en el pie del menú. */
    Optional<Llamado> findFirstByIdComensalOrderByIdDesc(Long idComensal);

    /** Los llamados activos de estas mesas, del más antiguo al más nuevo. */
    List<Llamado> findByIdSesionInAndEstadoInOrderByCreadoEnAscIdAsc(Collection<Long> idsSesion, Collection<EstadoLlamado> estados);

    List<Llamado> findByIdComensalAndEstadoIn(Long idComensal, Collection<EstadoLlamado> estados);

    /** Llamados de personas sin confirmar en la mesa: activos ahora, o hechos desde cierto momento. */
    List<Llamado> findByIdComensalInAndSinConfirmarTrue(Collection<Long> idsComensales);

    long countByIdSesionAndSinConfirmarTrueAndEstadoIn(Long idSesion, Collection<EstadoLlamado> estados);

    long countByIdSesionAndSinConfirmarTrueAndCreadoEnAfter(Long idSesion, Instant desde);
}
