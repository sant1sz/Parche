package com.sant1sz.parche.service;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.CocinaResponse;
import com.sant1sz.parche.dto.LineaPedidoResponse;
import com.sant1sz.parche.exception.ConflictoException;
import com.sant1sz.parche.exception.RecursoNoEncontradoException;
import com.sant1sz.parche.model.Comensal;
import com.sant1sz.parche.model.EstadoPedido;
import com.sant1sz.parche.model.ItemPedido;
import com.sant1sz.parche.model.Mesa;
import com.sant1sz.parche.model.Pedido;
import com.sant1sz.parche.model.SesionMesa;
import com.sant1sz.parche.repository.ComensalRepository;
import com.sant1sz.parche.repository.ItemPedidoRepository;
import com.sant1sz.parche.repository.MesaRepository;
import com.sant1sz.parche.repository.PagoComensalRepository;
import com.sant1sz.parche.repository.PedidoRepository;
import com.sant1sz.parche.repository.SesionMesaRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La cocina de un negocio: qué hay que preparar y los cambios de estado de cada pedido.
 *
 * <p>Estados: RECIBIDO ("Nuevo") → EN_PREPARACION ("Preparando") → LISTO → ENTREGADO. Desde Nuevo se
 * puede pasar directo a Listo (un tinto): pasa por EN_PREPARACION en la misma transacción, con sus dos
 * fechas. El mesero entrega o cancela (mientras no esté listo); la cocina también puede entregar.
 *
 * <p>Cada cambio bloquea la fila de la mesa y relee el pedido: dos toques seguidos, o dos pantallas a
 * la vez, no avanzan dos veces. Si el pedido ya no está en el estado esperado, responde 409.
 */
@Service
public class CocinaService {

    private static final String PEDIDO_NO_ENCONTRADO = "Ese pedido no está en la cocina.";
    private static final List<EstadoPedido> ACTIVOS =
            List.of(EstadoPedido.RECIBIDO, EstadoPedido.EN_PREPARACION, EstadoPedido.LISTO);

    private final PedidoRepository pedidos;
    private final ItemPedidoRepository items;
    private final ComensalRepository comensales;
    private final SesionMesaRepository sesiones;
    private final MesaRepository mesas;
    private final EntityManager em;
    private final PagoComensalRepository pagosComensal;
    private final ApplicationEventPublisher avisos;
    private final Clock reloj;

    public CocinaService(
            PedidoRepository pedidos,
            ItemPedidoRepository items,
            ComensalRepository comensales,
            SesionMesaRepository sesiones,
            MesaRepository mesas,
            EntityManager em,
            PagoComensalRepository pagosComensal,
            ApplicationEventPublisher avisos,
            Clock reloj) {
        this.pedidos = pedidos;
        this.items = items;
        this.comensales = comensales;
        this.sesiones = sesiones;
        this.mesas = mesas;
        this.em = em;
        this.pagosComensal = pagosComensal;
        this.avisos = avisos;
        this.reloj = reloj;
    }

    // ---------------------------------------------------------------------------------------------
    // Lectura

    @Transactional(readOnly = true)
    public CocinaResponse listar(UsuarioAutenticado usuario) {
        List<Object[]> filas = pedidos.paraLaCocina(usuario.idNegocio(), ACTIVOS);
        if (filas.isEmpty()) {
            return new CocinaResponse(List.of(), List.of());
        }
        List<Pedido> todos = filas.stream().map(f -> (Pedido) f[0]).toList();
        Map<Long, Instant> confirmado = filas.stream()
                .collect(Collectors.toMap(f -> ((Pedido) f[0]).getId(), f -> (Instant) f[1]));
        Map<Long, List<LineaPedidoResponse>> lineas = items
                .findByIdPedidoInOrderByIdAsc(todos.stream().map(Pedido::getId).toList()).stream()
                .collect(Collectors.groupingBy(ItemPedido::getIdPedido,
                        Collectors.mapping(LineaPedidoResponse::de, Collectors.toList())));
        Map<Long, SesionMesa> sesionesPorId = sesiones.findAllById(todos.stream().map(Pedido::getIdSesion).distinct().toList())
                .stream()
                .collect(Collectors.toMap(SesionMesa::getId, Function.identity()));
        Map<Long, Integer> numeroDeMesa = mesas.findAllById(sesionesPorId.values().stream().map(SesionMesa::getIdMesa).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Mesa::getId, Mesa::getNumero));

        List<CocinaResponse.Pedido> vista = todos.stream()
                .map(p -> {
                    Instant visibleDesde = p.getCreadoEn().isAfter(confirmado.get(p.getId())) ? p.getCreadoEn() : confirmado.get(p.getId());
                    int numero = numeroDeMesa.get(sesionesPorId.get(p.getIdSesion()).getIdMesa());
                    return new CocinaResponse.Pedido(p.getId(), p.getIdSesion(), numero, p.getEstado(), visibleDesde,
                            p.getListoEn(), p.getEstado() == EstadoPedido.CANCELADO, lineas.getOrDefault(p.getId(), List.of()));
                })
                .sorted(Comparator.comparing(CocinaResponse.Pedido::visibleDesde).thenComparing(CocinaResponse.Pedido::id))
                .toList();

        // Por preparar (y cancelaciones sin ver), agrupados por mesa: primero la que espera hace más tiempo.
        Map<Long, List<CocinaResponse.Pedido>> porMesa = vista.stream()
                .filter(p -> p.estado() != EstadoPedido.LISTO)
                .collect(Collectors.groupingBy(CocinaResponse.Pedido::idSesion, LinkedHashMap::new, Collectors.toList()));
        List<CocinaResponse.Mesa> mesasVista = porMesa.values().stream()
                .map(ps -> new CocinaResponse.Mesa(ps.getFirst().idSesion(), ps.getFirst().numeroMesa(), ps))
                .toList();
        List<CocinaResponse.Pedido> listos = vista.stream()
                .filter(p -> p.estado() == EstadoPedido.LISTO)
                .sorted(Comparator.comparing(CocinaResponse.Pedido::listoEn).thenComparing(CocinaResponse.Pedido::id))
                .toList();
        return new CocinaResponse(mesasVista, listos);
    }

    // ---------------------------------------------------------------------------------------------
    // Cambios de estado

    /** "Empezar": Nuevo → Preparando. */
    @Transactional
    public Pedido empezar(UsuarioAutenticado usuario, Long idPedido) {
        return cambiar(usuario, idPedido, (pedido, ahora) -> pasar(pedido, EstadoPedido.EN_PREPARACION, ahora));
    }

    /** "Listo" desde Preparando, o "Ya está listo" desde Nuevo (pasa por Preparando en el mismo momento). */
    @Transactional
    public Pedido listo(UsuarioAutenticado usuario, Long idPedido) {
        return cambiar(usuario, idPedido, (pedido, ahora) -> {
            if (pedido.getEstado() == EstadoPedido.RECIBIDO) {
                pasar(pedido, EstadoPedido.EN_PREPARACION, ahora);
            }
            pasar(pedido, EstadoPedido.LISTO, ahora);
        });
    }

    /** "Entregado": Listo → Entregado. Lo hace el mesero o, si entrega directo, la cocina. */
    @Transactional
    public Pedido entregar(UsuarioAutenticado usuario, Long idPedido) {
        return cambiar(usuario, idPedido, (pedido, ahora) -> pasar(pedido, EstadoPedido.ENTREGADO, ahora));
    }

    /**
     * El mesero cancela un pedido que todavía no está listo. La cocina lo ve tachado hasta "Entendido".
     * Con la mesa ya cerrada no se cancela nada: cambiaría la cuenta de una mesa que terminó.
     */
    @Transactional
    public Pedido cancelar(UsuarioAutenticado usuario, Long idPedido) {
        return cambiar(usuario, idPedido, (pedido, ahora) -> {
            if (!sesiones.findById(pedido.getIdSesion()).map(SesionMesa::activa).orElse(false)) {
                throw ConflictoException.mesaCerrada();
            }
            // Ya está pago: cancelarlo dejaría a alguien con un cobro de más.
            if (pagosComensal.existsByIdIdComensal(pedido.getIdComensal())) {
                throw ConflictoException.pedidoPagado();
            }
            pasar(pedido, EstadoPedido.CANCELADO, ahora);
        });
    }

    /** "Entendido": la cocina vio la cancelación y el pedido sale de su pantalla. */
    @Transactional
    public Pedido cancelacionVista(UsuarioAutenticado usuario, Long idPedido) {
        return cambiar(usuario, idPedido, (pedido, ahora) -> {
            if (pedido.getEstado() != EstadoPedido.CANCELADO) {
                throw ConflictoException.estadoDesactualizado();
            }
            pedido.marcarCancelacionVista(ahora);
        });
    }

    private interface Cambio {
        void aplicar(Pedido pedido, Instant ahora);
    }

    private Pedido cambiar(UsuarioAutenticado usuario, Long idPedido, Cambio cambio) {
        Pedido pedido = pedidos.findById(idPedido)
                .filter(p -> p.getIdNegocio().equals(usuario.idNegocio()))
                .orElseThrow(() -> new RecursoNoEncontradoException(PEDIDO_NO_ENCONTRADO));
        SesionMesa sesion = sesiones.findById(pedido.getIdSesion()).orElseThrow();
        mesas.bloquear(sesion.getIdMesa());
        // Releído con la mesa bloqueada: el estado es el de ahora, no el de antes de esperar el bloqueo.
        em.refresh(pedido);
        // Solo lo que la cocina ve: un pedido retenido (comensal sin confirmar) no se toca desde aquí.
        Comensal comensal = comensales.findById(pedido.getIdComensal()).orElseThrow();
        if (!comensal.confirmado()) {
            throw new RecursoNoEncontradoException(PEDIDO_NO_ENCONTRADO);
        }
        cambio.aplicar(pedido, reloj.instant());
        avisos.publishEvent(new AvisoTiempoReal.CambioEnMesa(pedido.getIdNegocio(), pedido.getIdSesion()));
        avisos.publishEvent(new AvisoTiempoReal.CambioEnCocina(pedido.getIdNegocio(), pedido.getIdSesion()));
        return pedido;
    }

    private static void pasar(Pedido pedido, EstadoPedido nuevo, Instant ahora) {
        if (!pedido.puedePasarA(nuevo)) {
            throw ConflictoException.estadoDesactualizado();
        }
        pedido.cambiarEstado(nuevo, ahora);
    }
}
