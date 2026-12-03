package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.Comensal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ComensalRepository extends JpaRepository<Comensal, Long> {

    Optional<Comensal> findByTokenHash(String tokenHash);

    List<Comensal> findByIdSesionOrderByOrdenAsc(Long idSesion);

    List<Comensal> findByIdSesionInOrderByOrdenAsc(Collection<Long> idsSesion);

    /** El último orden de llegada usado en la sesión, contando a los retirados (el orden no se reutiliza). */
    @Query("select coalesce(max(c.orden), 0) from Comensal c where c.idSesion = :idSesion")
    Number ultimoOrden(Long idSesion);

    long countByIdSesionAndRetiradoEnIsNull(Long idSesion);

    /** Personas en la mesa que todavía esperan que el mesero las confirme. */
    long countByIdSesionAndConfirmadoEnIsNullAndRetiradoEnIsNull(Long idSesion);

    boolean existsByIdSesionAndConfirmadoEnIsNotNullAndRetiradoEnIsNull(Long idSesion);

    /** De estas sesiones, las que tienen al menos un comensal confirmado y en la mesa. */
    @Query("""
            select distinct c.idSesion from Comensal c
            where c.idSesion in :idsSesion and c.confirmadoEn is not null and c.retiradoEn is null
            """)
    List<Long> sesionesConConfirmados(Collection<Long> idsSesion);
}
