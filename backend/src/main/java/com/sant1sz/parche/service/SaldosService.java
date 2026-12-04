package com.sant1sz.parche.service;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.CuentaMesaResponse;
import com.sant1sz.parche.dto.SaldoPendienteResponse;
import com.sant1sz.parche.model.Mesa;
import com.sant1sz.parche.model.SesionMesa;
import com.sant1sz.parche.repository.MesaRepository;
import com.sant1sz.parche.repository.SesionMesaRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Saldos pendientes": las mesas que se cerraron con plata pendiente (consumo sin pagar o pagos por
 * confirmar), de los últimos 30 días. Desde ahí se cobran con "Registrar pago" o se confirman los pagos;
 * el dueño puede darlas por perdidas (CuentaService.darPorPerdido). Un saldo sale de la lista cuando no
 * queda nada por cobrar o cuando se da por perdido. Solo del negocio de quien pregunta.
 */
@Service
public class SaldosService {

    /** Hasta cuándo atrás se muestran. */
    public static final Duration VENTANA = Duration.ofDays(30);

    private final SesionMesaRepository sesiones;
    private final MesaRepository mesas;
    private final CuentaService cuentas;
    private final Clock reloj;

    public SaldosService(SesionMesaRepository sesiones, MesaRepository mesas, CuentaService cuentas, Clock reloj) {
        this.sesiones = sesiones;
        this.mesas = mesas;
        this.cuentas = cuentas;
        this.reloj = reloj;
    }

    /** De la que se cerró más recientemente a la más antigua. */
    @Transactional(readOnly = true)
    public List<SaldoPendienteResponse> listar(UsuarioAutenticado usuario) {
        List<SesionMesa> candidatas = sesiones.cerradasConSaldo(usuario.idNegocio(), reloj.instant().minus(VENTANA));
        if (candidatas.isEmpty()) {
            return List.of();
        }
        List<Long> ids = candidatas.stream().map(SesionMesa::getId).toList();
        Map<Long, CuentaMesaResponse> porSesion = cuentas.cuentasDeMesas(ids);
        Map<Long, Mesa> mesasPorId = mesas.findAllById(candidatas.stream().map(SesionMesa::getIdMesa).toList()).stream()
                .collect(Collectors.toMap(Mesa::getId, Function.identity()));
        return candidatas.stream()
                // La consulta es el primer filtro; aquí cuenta el mismo cálculo que ve el mesero en la mesa.
                .filter(s -> {
                    CuentaMesaResponse c = porSesion.get(s.getId());
                    return c != null && c.pendiente() + c.porConfirmar() > 0;
                })
                .map(s -> new SaldoPendienteResponse(s.getId(), mesasPorId.get(s.getIdMesa()).getNumero(), s.getAbiertaEn(),
                        s.getCerradaEn(), porSesion.get(s.getId())))
                .toList();
    }
}
