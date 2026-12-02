package com.sant1sz.parche.service;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.MesaPersonalResponse;
import com.sant1sz.parche.exception.ConflictoException;
import com.sant1sz.parche.exception.RecursoNoEncontradoException;
import com.sant1sz.parche.model.Comensal;
import com.sant1sz.parche.model.EstadoSesion;
import com.sant1sz.parche.model.Mesa;
import com.sant1sz.parche.model.SesionMesa;
import com.sant1sz.parche.repository.ComensalRepository;
import com.sant1sz.parche.repository.MesaRepository;
import com.sant1sz.parche.repository.SesionMesaRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Las mesas vistas por el personal: quién está en cada una, confirmar a los comensales, retirar a
 * quien no está y cerrar la mesa. Todo se limita al negocio de quien tiene la sesión: una sesión de
 * otro negocio responde como si no existiera.
 */
@Service
public class MesasPersonalService {

    private static final String SESION_NO_ENCONTRADA = "No encontramos esa mesa abierta.";

    private final SesionMesaRepository sesiones;
    private final ComensalRepository comensales;
    private final MesaRepository mesas;
    private final Clock reloj;

    public MesasPersonalService(
            SesionMesaRepository sesiones, ComensalRepository comensales, MesaRepository mesas, Clock reloj) {
        this.sesiones = sesiones;
        this.comensales = comensales;
        this.mesas = mesas;
        this.reloj = reloj;
    }

    /** Mesas con una sesión no cerrada, de la que se abrió primero a la última. */
    @Transactional(readOnly = true)
    public List<MesaPersonalResponse> listar(UsuarioAutenticado usuario) {
        List<SesionMesa> activas = sesiones.findByIdNegocioAndEstadoNotOrderByAbiertaEnAsc(
                usuario.idNegocio(), EstadoSesion.CERRADA);
        if (activas.isEmpty()) {
            return List.of();
        }
        Map<Long, List<Comensal>> porSesion = comensales
                .findByIdSesionInOrderByOrdenAsc(activas.stream().map(SesionMesa::getId).toList())
                .stream()
                .filter(c -> !c.retirado())
                .collect(Collectors.groupingBy(Comensal::getIdSesion));
        Map<Long, Mesa> mesasPorId = mesas.findAllById(activas.stream().map(SesionMesa::getIdMesa).toList())
                .stream()
                .collect(Collectors.toMap(Mesa::getId, Function.identity()));
        Instant ahora = reloj.instant();
        return activas.stream()
                .map(s -> respuesta(s, mesasPorId.get(s.getIdMesa()), porSesion.getOrDefault(s.getId(), List.of()), ahora))
                .toList();
    }

    /**
     * Confirma que estas personas están en la mesa: desde ahora sus pedidos llegan a la cocina. Se
     * confirman solo las que el mesero tenía en pantalla; si la lista cambió (alguien fue retirado),
     * responde 409 para que la revise.
     */
    @Transactional
    public MesaPersonalResponse confirmar(UsuarioAutenticado usuario, Long idSesion, List<Long> idsComensales) {
        SesionMesa sesion = sesionActiva(usuario, idSesion);
        Map<Long, Comensal> deLaSesion = comensales.findByIdSesionOrderByOrdenAsc(sesion.getId()).stream()
                .collect(Collectors.toMap(Comensal::getId, Function.identity()));
        Set<Long> pedidos = new HashSet<>(idsComensales);
        for (Long id : pedidos) {
            Comensal comensal = deLaSesion.get(id);
            if (comensal == null) {
                throw new RecursoNoEncontradoException("Esa persona no está en esta mesa.");
            }
            if (comensal.retirado()) {
                throw ConflictoException.listaDesactualizada();
            }
        }
        Instant ahora = reloj.instant();
        pedidos.forEach(id -> deLaSesion.get(id).confirmar(usuario.id(), ahora));
        return respuesta(usuario, sesion);
    }

    /** La persona no está en la mesa: su lugar deja de valer de inmediato. */
    @Transactional
    public MesaPersonalResponse retirar(UsuarioAutenticado usuario, Long idSesion, Long idComensal) {
        SesionMesa sesion = sesionActiva(usuario, idSesion);
        Comensal comensal = comensales.findById(idComensal)
                .filter(c -> c.getIdSesion().equals(sesion.getId()))
                .orElseThrow(() -> new RecursoNoEncontradoException("Esa persona no está en esta mesa."));
        comensal.retirar(usuario.id(), reloj.instant());
        return respuesta(usuario, sesion);
    }

    /** Cierra la mesa. Los lugares de sus comensales dejan de valer. */
    @Transactional
    public void cerrar(UsuarioAutenticado usuario, Long idSesion) {
        sesionActiva(usuario, idSesion).cerrar(usuario.id(), reloj.instant());
    }

    private SesionMesa sesionActiva(UsuarioAutenticado usuario, Long idSesion) {
        SesionMesa sesion = sesiones.findByIdAndIdNegocio(idSesion, usuario.idNegocio())
                .orElseThrow(() -> new RecursoNoEncontradoException(SESION_NO_ENCONTRADA));
        if (!sesion.activa()) {
            throw ConflictoException.mesaCerrada();
        }
        return sesion;
    }

    private MesaPersonalResponse respuesta(UsuarioAutenticado usuario, SesionMesa sesion) {
        comensales.flush();
        List<Comensal> enLaMesa = comensales.findByIdSesionOrderByOrdenAsc(sesion.getId()).stream()
                .filter(c -> !c.retirado())
                .toList();
        Mesa mesa = mesas.findById(sesion.getIdMesa()).orElseThrow();
        return respuesta(sesion, mesa, enLaMesa, reloj.instant());
    }

    private static MesaPersonalResponse respuesta(SesionMesa sesion, Mesa mesa, List<Comensal> enLaMesa, Instant ahora) {
        return new MesaPersonalResponse(
                sesion.getId(),
                mesa.getNumero(),
                sesion.getEstado(),
                sesion.getAbiertaEn(),
                sesion.getUltimaActividadEn(),
                ReglasInactividad.revisar(sesion, ahora),
                (int) enLaMesa.stream().filter(c -> !c.confirmado()).count(),
                enLaMesa.stream()
                        .map(c -> new MesaPersonalResponse.Comensal(c.getId(), c.getNombre(), c.getOrden(), c.confirmado()))
                        .toList());
    }
}
