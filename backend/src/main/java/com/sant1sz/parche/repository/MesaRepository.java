package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.Mesa;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MesaRepository extends JpaRepository<Mesa, Long> {

    /** Busca una mesa activa de un negocio activo, trayendo el negocio en la misma consulta. */
    @Query("""
            select m from Mesa m
            join fetch m.negocio n
            where m.token = :token and m.activa = true and n.activo = true
            """)
    Optional<Mesa> buscarActivaPorToken(String token);

    /** Las mesas activas del negocio, por número: para "Abrir mesa". */
    List<Mesa> findByNegocioIdAndActivaTrueOrderByNumeroAsc(Long idNegocio);

    /**
     * Bloquea la fila de la mesa (solo esa fila) hasta el fin de la transacción. Así, si dos personas
     * escanean a la vez, no se abren dos sesiones ni se repite el orden de llegada.
     */
    @Query(value = "select id from mesa where id = :id for update", nativeQuery = true)
    Long bloquear(Long id);

    /** Estas mesas con su negocio, en una consulta. */
    @Query("select m from Mesa m join fetch m.negocio where m.id in :ids")
    List<Mesa> buscarConNegocio(Collection<Long> ids);
}
