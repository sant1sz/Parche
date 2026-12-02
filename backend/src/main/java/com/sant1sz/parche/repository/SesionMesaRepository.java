package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.EstadoSesion;
import com.sant1sz.parche.model.SesionMesa;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SesionMesaRepository extends JpaRepository<SesionMesa, Long> {

    /** La sesión no cerrada de una mesa (hay a lo sumo una). */
    Optional<SesionMesa> findFirstByIdMesaAndEstadoNot(Long idMesa, EstadoSesion estado);

    Optional<SesionMesa> findByIdAndIdNegocio(Long id, Long idNegocio);

    List<SesionMesa> findByIdNegocioAndEstadoNotOrderByAbiertaEnAsc(Long idNegocio, EstadoSesion estado);
}
