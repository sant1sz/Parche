package com.sant1sz.parche.service;

import com.sant1sz.parche.model.SesionMesa;
import com.sant1sz.parche.repository.ComensalRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cuándo una sesión de mesa quedó abandonada. Es el mismo criterio al escanear, en cada petición del
 * comensal, en el latido del tiempo real y en la vista del mesero:
 * <ol>
 *   <li>pasó el tiempo de {@link ReglasInactividad} sin actividad, y</li>
 *   <li>no tiene plata pendiente: consumo sin pagar ni pagos por confirmar
 *       ({@link CuentaService#conPendientes}). Una mesa así nunca se cierra sola: la cierra el mesero
 *       con la lista de pendientes. Los pedidos sin entregar no la detienen si ya están pagados.</li>
 * </ol>
 * Lo segundo solo se consulta para las sesiones que ya pasaron el tiempo: una mesa con actividad
 * reciente no cuesta ninguna consulta de más. Una mesa que sigue abierta por tener pendientes sí
 * calcula su cuenta en cada revisión, hasta que el mesero la cierre. No cambia datos.
 */
@Service
public class InactividadService {

    private final ComensalRepository comensales;
    private final CuentaService cuentas;

    public InactividadService(ComensalRepository comensales, CuentaService cuentas) {
        this.comensales = comensales;
        this.cuentas = cuentas;
    }

    @Transactional(readOnly = true)
    public boolean abandonada(SesionMesa sesion, Instant ahora) {
        return !abandonadas(List.of(sesion), ahora).isEmpty();
    }

    /** De estas sesiones, los ids de las abandonadas. */
    @Transactional(readOnly = true)
    public Set<Long> abandonadas(Collection<SesionMesa> sesiones, Instant ahora) {
        // Lo barato primero: sin el tiempo más corto, ninguna puede estar abandonada.
        List<SesionMesa> vencidas = sesiones.stream()
                .filter(s -> ReglasInactividad.sinActividad(s, ahora).compareTo(ReglasInactividad.SIN_CONFIRMAR) >= 0)
                .toList();
        if (vencidas.isEmpty()) {
            return Set.of();
        }
        Set<Long> conConfirmados = new HashSet<>(
                comensales.sesionesConConfirmados(vencidas.stream().map(SesionMesa::getId).toList()));
        Set<Long> abandonadas = vencidas.stream()
                .filter(s -> ReglasInactividad.abandonada(s, conConfirmados.contains(s.getId()), ahora))
                .map(SesionMesa::getId)
                .collect(Collectors.toCollection(HashSet::new));
        if (!abandonadas.isEmpty()) {
            abandonadas.removeAll(cuentas.conPendientes(abandonadas));
        }
        return abandonadas;
    }
}
