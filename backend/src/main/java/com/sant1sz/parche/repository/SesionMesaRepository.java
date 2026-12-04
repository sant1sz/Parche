package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.EstadoSesion;
import com.sant1sz.parche.model.SesionMesa;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SesionMesaRepository extends JpaRepository<SesionMesa, Long> {

    /** La sesión no cerrada de una mesa (hay a lo sumo una). */
    Optional<SesionMesa> findFirstByIdMesaAndEstadoNot(Long idMesa, EstadoSesion estado);

    Optional<SesionMesa> findByIdAndIdNegocio(Long id, Long idNegocio);

    List<SesionMesa> findByIdNegocioAndEstadoNotOrderByAbiertaEnAsc(Long idNegocio, EstadoSesion estado);

    /**
     * Las sesiones cerradas desde {@code desde} que nadie dio por perdidas y tienen plata pendiente:
     * consumo de alguien confirmado, en un pedido no cancelado, que ningún pago cubre, o un pago por
     * confirmar. Es el primer filtro de "Saldos pendientes"; el cálculo exacto lo hace CuentaService.
     */
    @Query(value = """
            SELECT s.* FROM sesion_mesa s
            WHERE s.id_negocio = :idNegocio AND s.estado = 'CERRADA' AND s.saldo_perdido_en IS NULL
              AND s.cerrada_en >= :desde
              AND (EXISTS (SELECT 1 FROM item_pedido i
                           JOIN pedido p ON p.id = i.id_pedido
                           JOIN comensal c ON c.id = i.id_comensal
                           WHERE i.id_sesion = s.id AND p.estado <> 'CANCELADO' AND c.confirmado_en IS NOT NULL
                             AND NOT EXISTS (SELECT 1 FROM pago_comensal pc WHERE pc.id_comensal = c.id))
                   OR EXISTS (SELECT 1 FROM pago pg WHERE pg.id_sesion = s.id AND pg.estado = 'AVISADO'))
            ORDER BY s.cerrada_en DESC, s.id DESC
            """, nativeQuery = true)
    List<SesionMesa> cerradasConSaldo(@Param("idNegocio") Long idNegocio, @Param("desde") Instant desde);
}
