package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.Pago;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PagoRepository extends JpaRepository<Pago, Long> {

    List<Pago> findByIdSesionInOrderByIdAsc(Collection<Long> idsSesion);
}
