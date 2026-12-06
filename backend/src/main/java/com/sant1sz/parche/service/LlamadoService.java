package com.sant1sz.parche.service;

import com.sant1sz.parche.config.ComensalActual;
import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.MesaComensalResponse;
import com.sant1sz.parche.dto.MesaPersonalResponse;
import com.sant1sz.parche.exception.ConflictoException;
import com.sant1sz.parche.exception.RecursoNoEncontradoException;
import com.sant1sz.parche.model.Comensal;
import com.sant1sz.parche.model.EstadoLlamado;
import com.sant1sz.parche.model.Llamado;
import com.sant1sz.parche.model.MotivoLlamado;
import com.sant1sz.parche.model.SesionMesa;
import com.sant1sz.parche.model.Usuario;
import com.sant1sz.parche.repository.ComensalRepository;
import com.sant1sz.parche.repository.LlamadoRepository;
import com.sant1sz.parche.repository.MesaRepository;
import com.sant1sz.parche.repository.SesionMesaRepository;
import com.sant1sz.parche.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Llamar al mesero: el comensal llama con un motivo opcional, el mesero responde "Voy" y "Atendido".
 * Cada cambio avisa a la mesa y al personal del negocio por el tiempo real (CambioEnMesa); la cocina
 * no recibe nada.
 *
 * <p>Límites: un llamado activo por persona (la base lo garantiza), {@link #ESPERA_ENTRE_LLAMADOS}
 * después de cancelar uno ("Ya no lo necesito"; después de "Atendido" se puede llamar enseguida), y para quien no está confirmado (una foto del QR) como mucho
 * {@link #ACTIVOS_SIN_CONFIRMAR} activos y {@link #SIN_CONFIRMAR_POR_VENTANA} cada
 * {@link #VENTANA_SIN_CONFIRMAR} por mesa.
 */
@Service
public class LlamadoService {

    public static final Duration ESPERA_ENTRE_LLAMADOS = Duration.ofSeconds(30);
    public static final int ACTIVOS_SIN_CONFIRMAR = 2;
    public static final int SIN_CONFIRMAR_POR_VENTANA = 3;
    public static final Duration VENTANA_SIN_CONFIRMAR = Duration.ofMinutes(10);
    /** "Recordar al mesero" se puede usar una vez cada este tiempo, sin "Voy". */
    public static final Duration RECORDAR_CADA = Duration.ofMinutes(3);
    /** Cuánto se sigue viendo "Atendido" en el pie del comensal. */
    public static final Duration ATENDIDO_VISIBLE = Duration.ofMinutes(2);

    private final LlamadoRepository llamados;
    private final ComensalRepository comensales;
    private final SesionMesaRepository sesiones;
    private final MesaRepository mesas;
    private final UsuarioRepository usuarios;
    private final EntityManager em;
    private final ApplicationEventPublisher avisos;
    private final Clock reloj;

    public LlamadoService(
            LlamadoRepository llamados,
            ComensalRepository comensales,
            SesionMesaRepository sesiones,
            MesaRepository mesas,
            UsuarioRepository usuarios,
            EntityManager em,
            ApplicationEventPublisher avisos,
            Clock reloj) {
        this.llamados = llamados;
        this.comensales = comensales;
        this.sesiones = sesiones;
        this.mesas = mesas;
        this.usuarios = usuarios;
        this.em = em;
        this.avisos = avisos;
        this.reloj = reloj;
    }

    // ---------------------------------------------------------------------------------------------
    // El comensal

    /** Llama al mesero. Si ya tiene un llamado activo, no crea otro (tocar dos veces no suena dos veces). */
    @Transactional
    public void llamar(ComensalActual actual, MotivoLlamado motivo) {
        SesionMesa sesion = sesionBloqueada(actual);
        Comensal comensal = comensales.findById(actual.idComensal()).orElseThrow();
        Instant ahora = reloj.instant();
        Llamado ultimo = llamados.findFirstByIdComensalOrderByIdDesc(comensal.getId()).orElse(null);
        if (ultimo != null && ultimo.activo()) {
            // Tocar dos veces no suena dos veces; si eligió otro motivo, el mesero ve el último.
            if (ultimo.getEstado() == EstadoLlamado.PENDIENTE && motivo != null && motivo != ultimo.getMotivo()) {
                ultimo.cambiarMotivo(motivo);
                avisarCambio(sesion);
            }
            return;
        }
        if (esperaParaLlamar(ultimo, ahora).isPositive()) {
            throw ConflictoException.llamadoReciente();
        }
        if (!comensal.confirmado()) {
            Long idSesion = sesion.getId();
            if (llamados.countByIdSesionAndSinConfirmarTrueAndEstadoIn(idSesion, EstadoLlamado.ACTIVOS) >= ACTIVOS_SIN_CONFIRMAR
                    || llamados.countByIdSesionAndSinConfirmarTrueAndCreadoEnAfter(idSesion, ahora.minus(VENTANA_SIN_CONFIRMAR))
                            >= SIN_CONFIRMAR_POR_VENTANA) {
                throw ConflictoException.llamadosSinConfirmar();
            }
        }
        llamados.save(new Llamado(comensal, motivo, ahora));
        // Como en el carrito: lo que hace alguien sin confirmar no mantiene viva la sesión.
        if (comensal.confirmado()) {
            sesion.registrarActividad(ahora);
        }
        avisarCambio(sesion);
        avisos.publishEvent(new AvisoPush(sesion.getIdNegocio(), sesion.getId(), AvisoPush.Tipo.LLAMADO));
    }

    /** "Ya no lo necesito". Sin llamado activo no hace nada. */
    @Transactional
    public void cancelar(ComensalActual actual) {
        SesionMesa sesion = sesionBloqueada(actual);
        Instant ahora = reloj.instant();
        List<Llamado> activos = llamados.findByIdComensalAndEstadoIn(actual.idComensal(), EstadoLlamado.ACTIVOS);
        activos.forEach(l -> l.cancelar(ahora));
        if (!activos.isEmpty()) {
            avisarCambio(sesion);
        }
    }

    /** "Recordar al mesero": vuelve a sonar, como mucho una vez cada {@link #RECORDAR_CADA}, sin "Voy". */
    @Transactional
    public void recordar(ComensalActual actual) {
        SesionMesa sesion = sesionBloqueada(actual);
        Instant ahora = reloj.instant();
        Llamado llamado = llamados.findByIdComensalAndEstadoIn(actual.idComensal(), EstadoLlamado.ACTIVOS).stream()
                .findFirst()
                .orElseThrow(ConflictoException::sinLlamado);
        if (llamado.getEstado() == EstadoLlamado.EN_CAMINO) {
            throw ConflictoException.meseroEnCamino();
        }
        if (llamado.ultimoAviso().plus(RECORDAR_CADA).isAfter(ahora)) {
            throw ConflictoException.recordarPronto();
        }
        llamado.recordar(ahora);
        avisarCambio(sesion);
        avisos.publishEvent(new AvisoPush(sesion.getIdNegocio(), sesion.getId(), AvisoPush.Tipo.RECORDATORIO));
    }

    /**
     * Lo que la persona necesita para la campana, con una sola consulta: su llamado (el activo, o el
     * último atendido durante {@link #ATENDIDO_VISIBLE}; null si no hay) y cuántos segundos faltan para
     * poder llamar otra vez (0 si ya puede). Las esperas se envían en segundos y no como una hora, para
     * no depender del reloj del celular.
     */
    @Transactional(readOnly = true)
    public ParaElComensal paraElComensal(Long idComensal) {
        Instant ahora = reloj.instant();
        Llamado ultimo = llamados.findFirstByIdComensalOrderByIdDesc(idComensal).orElse(null);
        MesaComensalResponse.MiLlamado mio = null;
        if (ultimo != null
                && (ultimo.activo()
                        || (ultimo.getEstado() == EstadoLlamado.ATENDIDO
                                && ultimo.getTerminadoEn().plus(ATENDIDO_VISIBLE).isAfter(ahora)))) {
            mio = new MesaComensalResponse.MiLlamado(
                    ultimo.getEstado(),
                    ultimo.getMotivo(),
                    ultimo.getCreadoEn(),
                    ultimo.getEstado() == EstadoLlamado.PENDIENTE
                            ? segundos(Duration.between(ahora, ultimo.ultimoAviso().plus(RECORDAR_CADA)))
                            : null);
        }
        return new ParaElComensal(mio, segundos(esperaParaLlamar(ultimo, ahora)));
    }

    /** Su llamado y la espera para llamar, para {@link MesaComensalResponse}. */
    public record ParaElComensal(MesaComensalResponse.MiLlamado miLlamado, int segundosParaLlamar) {
    }

    /** Hacia arriba y nunca negativo: con 0,4 s de espera, todavía no se puede. */
    private static int segundos(Duration espera) {
        return espera.isPositive() ? (int) Math.ceil(espera.toMillis() / 1000.0) : 0;
    }

    /** Solo después de cancelar: tocar "Ya no lo necesito" y volver a llamar en ráfaga no suena sin fin. */
    private static Duration esperaParaLlamar(Llamado ultimo, Instant ahora) {
        if (ultimo == null || ultimo.getEstado() != EstadoLlamado.CANCELADO) {
            return Duration.ZERO;
        }
        return Duration.between(ahora, ultimo.getTerminadoEn().plus(ESPERA_ENTRE_LLAMADOS));
    }

    // ---------------------------------------------------------------------------------------------
    // El mesero

    /** "Voy". Si otro mesero ya va, responde 409 con su nombre. Devuelve la sesión del llamado. */
    @Transactional
    public Long voy(UsuarioAutenticado usuario, Long idLlamado) {
        Llamado llamado = llamadoBloqueado(usuario, idLlamado);
        if (llamado.getEstado() == EstadoLlamado.EN_CAMINO) {
            if (llamado.getEnCaminoPor().equals(usuario.id())) {
                return llamado.getIdSesion();
            }
            throw ConflictoException.yaVa(nombreDe(llamado.getEnCaminoPor()));
        }
        if (!llamado.activo()) {
            throw ConflictoException.llamadoTerminado();
        }
        llamado.enCamino(usuario.id(), reloj.instant());
        avisarCambio(llamado);
        return llamado.getIdSesion();
    }

    /** "Atendido", con o sin "Voy" antes. Si ya estaba atendido, no cambia nada. Devuelve la sesión. */
    @Transactional
    public Long atendido(UsuarioAutenticado usuario, Long idLlamado) {
        Llamado llamado = llamadoBloqueado(usuario, idLlamado);
        if (llamado.getEstado() == EstadoLlamado.ATENDIDO) {
            return llamado.getIdSesion();
        }
        if (!llamado.activo()) {
            throw ConflictoException.llamadoTerminado();
        }
        llamado.atender(usuario.id(), reloj.instant());
        avisarCambio(llamado);
        return llamado.getIdSesion();
    }

    /** Los llamados activos de estas mesas, del más antiguo al más nuevo, con quién va (si alguien tocó "Voy"). */
    @Transactional(readOnly = true)
    public Map<Long, List<MesaPersonalResponse.Llamado>> activosDeMesas(Collection<Long> idsSesion) {
        if (idsSesion.isEmpty()) {
            return Map.of();
        }
        llamados.flush();
        List<Llamado> activos = llamados.findByIdSesionInAndEstadoInOrderByCreadoEnAscIdAsc(idsSesion, EstadoLlamado.ACTIVOS);
        if (activos.isEmpty()) {
            return Map.of();
        }
        Map<Long, Comensal> comensalesPorId = comensales.findAllById(activos.stream().map(Llamado::getIdComensal).toList())
                .stream()
                .collect(Collectors.toMap(Comensal::getId, Function.identity()));
        Map<Long, String> nombres = usuarios.findAllById(activos.stream()
                        .map(Llamado::getEnCaminoPor)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Usuario::getId, Usuario::getNombre));
        return activos.stream().collect(Collectors.groupingBy(Llamado::getIdSesion, Collectors.mapping(l -> {
            Comensal c = comensalesPorId.get(l.getIdComensal());
            return new MesaPersonalResponse.Llamado(
                    l.getId(), c.getId(), c.getNombre(), !c.confirmado(), l.getMotivo(), l.getEstado(),
                    l.getCreadoEn(), l.getRecordadoEn(), l.getEnCaminoPor() == null ? null : nombres.get(l.getEnCaminoPor()));
        }, Collectors.toList())));
    }

    // ---------------------------------------------------------------------------------------------
    // Al confirmar o quitar a la persona y al cerrar la mesa (quien llama ya tiene la mesa bloqueada)

    /** El mesero confirmó a estas personas: sus llamados dejan de contar como de alguien sin confirmar. */
    @Transactional
    public void personasConfirmadas(Collection<Long> idsComensales) {
        llamados.findByIdComensalInAndSinConfirmarTrue(idsComensales).forEach(Llamado::personaConfirmada);
    }

    public void descartarDe(Comensal comensal, Instant ahora) {
        llamados.findByIdComensalAndEstadoIn(comensal.getId(), EstadoLlamado.ACTIVOS).forEach(l -> l.descartar(ahora));
    }

    public void descartarDeSesion(Long idSesion, Instant ahora) {
        llamados.findByIdSesionInAndEstadoInOrderByCreadoEnAscIdAsc(List.of(idSesion), EstadoLlamado.ACTIVOS)
                .forEach(l -> l.descartar(ahora));
    }

    // ---------------------------------------------------------------------------------------------

    /** La sesión del comensal, con la mesa bloqueada (como pedir y pagar): no se cruza con cerrar ni quitar. */
    private SesionMesa sesionBloqueada(ComensalActual actual) {
        mesas.bloquear(actual.idMesa());
        return sesiones.findById(actual.idSesion()).filter(SesionMesa::activa).orElseThrow(ConflictoException::mesaCerrada);
    }

    /** El llamado de este negocio, releído con su mesa bloqueada: otro mesero pudo cambiarlo. */
    private Llamado llamadoBloqueado(UsuarioAutenticado usuario, Long idLlamado) {
        Llamado llamado = llamados.findById(idLlamado)
                .filter(l -> l.getIdNegocio().equals(usuario.idNegocio()))
                .orElseThrow(() -> new RecursoNoEncontradoException("No encontramos ese llamado."));
        SesionMesa sesion = sesiones.findById(llamado.getIdSesion()).orElseThrow();
        mesas.bloquear(sesion.getIdMesa());
        em.refresh(llamado);
        return llamado;
    }

    private String nombreDe(Long idUsuario) {
        return usuarios.findById(idUsuario).map(Usuario::getNombre).orElse("otra persona");
    }

    private void avisarCambio(SesionMesa sesion) {
        avisos.publishEvent(new AvisoTiempoReal.CambioEnMesa(sesion.getIdNegocio(), sesion.getId()));
    }

    private void avisarCambio(Llamado llamado) {
        avisos.publishEvent(new AvisoTiempoReal.CambioEnMesa(llamado.getIdNegocio(), llamado.getIdSesion()));
    }
}
