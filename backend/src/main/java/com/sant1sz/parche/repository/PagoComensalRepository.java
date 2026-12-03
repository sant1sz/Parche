package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.PagoComensal;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PagoComensalRepository extends JpaRepository<PagoComensal, PagoComensal.Id> {

    List<PagoComensal> findByIdSesionIn(Collection<Long> idsSesion);

    /** Si el comensal ya está cubierto por algún pago (avisado o confirmado). */
    boolean existsByIdIdComensal(Long idComensal);

    List<PagoComensal> findByIdIdPago(Long idPago);
}
