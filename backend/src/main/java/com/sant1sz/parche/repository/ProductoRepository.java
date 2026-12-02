package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.Producto;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductoRepository extends JpaRepository<Producto, Long> {

    List<Producto> findByIdNegocioAndDisponibleTrueOrderByOrdenAscIdAsc(Long idNegocio);

    /** Todos los productos del negocio, disponibles o no (el menú del comensal muestra los agotados). */
    List<Producto> findByIdNegocioOrderByOrdenAscIdAsc(Long idNegocio);

    Optional<Producto> findByIdAndIdNegocio(Long id, Long idNegocio);
}
