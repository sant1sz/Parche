package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.PagoRechazado;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PagoRechazadoRepository extends JpaRepository<PagoRechazado, Long> {

    List<PagoRechazado> findByIdSesionInOrderByRechazadoEnAsc(Collection<Long> idsSesion);
}
