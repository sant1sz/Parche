package com.sant1sz.parche.service;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.CuentaMesaResponse;
import com.sant1sz.parche.dto.LineaPedidoResponse;
import com.sant1sz.parche.dto.MesaPersonalResponse;
import com.sant1sz.parche.dto.RetirarComensalRequest;
import com.sant1sz.parche.exception.ConflictoException;
import com.sant1sz.parche.exception.RecursoNoEncontradoException;
import com.sant1sz.parche.model.Comensal;
import com.sant1sz.parche.model.EstadoPedido;
import com.sant1sz.parche.model.EstadoSesion;
import com.sant1sz.parche.model.ItemPedido;
import com.sant1sz.parche.model.Mesa;
import com.sant1sz.parche.model.Pedido;
import com.sant1sz.parche.model.SesionMesa;
import com.sant1sz.parche.repository.ComensalRepository;
import com.sant1sz.parche.repository.ItemPedidoRepository;
import com.sant1sz.parche.repository.MesaRepository;
import com.sant1sz.parche.repository.PedidoRepository;
import com.sant1sz.parche.repository.SesionMesaRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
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
    private final PedidoRepository pedidos;
    private final ItemPedidoRepository items;
    private final EntityManager em;
    private final CuentaService cuentas;
    private final LlamadoService llamados;
    private final InactividadService inactividad;
    private final ApplicationEventPublisher avisos;
    private final Clock reloj;

    public MesasPersonalService(
            SesionMesaRepository sesiones,
            ComensalRepository comensales,
            MesaRepository mesas,
            PedidoRepository pedidos,
            ItemPedidoRepository items,
            EntityManager em,
            CuentaService cuentas,
            LlamadoService llamados,
            InactividadService inactividad,
            ApplicationEventPublisher avisos,
            Clock reloj) {
        this.sesiones = sesiones;
        this.comensales = comensales;
        this.mesas = mesas;
        this.pedidos = pedidos;
        this.items = items;
        this.em = em;
        this.cuentas = cuentas;
        this.llamados = llamados;
        this.inactividad = inactividad;
        this.avisos = avisos;
        this.reloj = reloj;
    }

    /**
     * Mesas con una sesión vigente, de la que se abrió primero a la última. Las abandonadas (ver
     * {@link InactividadService}: una mesa con algo pendiente nunca lo está) no
     * aparecen: para sus comensales ya terminaron, y se cierran cuando alguien vuelve a escanear.
     */
    @Transactional(readOnly = true)
    public List<MesaPersonalResponse> listar(UsuarioAutenticado usuario) {
        Instant ahora = reloj.instant();
        List<SesionMesa> sinCerrar = sesiones.findByIdNegocioAndEstadoNotOrderByAbiertaEnAsc(usuario.idNegocio(), EstadoSesion.CERRADA);
        Set<Long> abandonadas = inactividad.abandonadas(sinCerrar, ahora);
        List<SesionMesa> activas = sinCerrar.stream().filter(s -> !abandonadas.contains(s.getId())).toList();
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
        Map<Long, List<Pedido>> recibidosPorSesion = pedidos
                .findByIdSesionInAndEstado(activas.stream().map(SesionMesa::getId).toList(), EstadoPedido.RECIBIDO)
                .stream()
                .collect(Collectors.groupingBy(Pedido::getIdSesion));
        Map<Long, Totales> totales = totales(usuario, activas.stream().map(SesionMesa::getId).toList());
        Map<Long, List<MesaPersonalResponse.PedidoEnCocina>> enCocina = enCocina(activas.stream().map(SesionMesa::getId).toList());
        Map<Long, CuentaMesaResponse> cuentasPorSesion = cuentas.cuentasDeMesas(activas.stream().map(SesionMesa::getId).toList());
        Map<Long, List<MesaPersonalResponse.Llamado>> llamadosPorSesion =
                llamados.activosDeMesas(activas.stream().map(SesionMesa::getId).toList());
        return activas.stream()
                .map(s -> respuesta(
                        s,
                        mesasPorId.get(s.getIdMesa()),
                        porSesion.getOrDefault(s.getId(), List.of()),
                        recibidosPorSesion.getOrDefault(s.getId(), List.of()),
                        totales,
                        enCocina.getOrDefault(s.getId(), List.of()),
                        cuentasPorSesion.get(s.getId()),
                        llamadosPorSesion.getOrDefault(s.getId(), List.of()),
                        ahora))
                .toList();
    }

    /** Una mesa del negocio, como en la lista (después de entregar o cancelar un pedido). */
    @Transactional(readOnly = true)
    public MesaPersonalResponse mesa(UsuarioAutenticado usuario, Long idSesion) {
        SesionMesa sesion = sesiones.findById(idSesion)
                .filter(s -> s.getIdNegocio().equals(usuario.idNegocio()))
                .orElseThrow(() -> new RecursoNoEncontradoException(SESION_NO_ENCONTRADA));
        return respuesta(usuario, sesion);
    }

    /**
     * Confirma que estas personas están en la mesa: desde ahora sus pedidos llegan a la cocina. Se
     * confirman solo las que el mesero tenía en pantalla; si la lista cambió (alguien fue retirado),
     * responde 409 para que la revise.
     *
     * <p>En una mesa que lleva más de 2 horas sin actividad y tiene algo pendiente, puede que el grupo
     * anterior se haya ido y quien escaneó sea de otro: responde 409 (PENDIENTES_DE_ANTES) con la lista,
     * salvo que el mesero ya la haya visto y diga que es el mismo grupo ({@code revisado}).
     */
    @Transactional
    public MesaPersonalResponse confirmar(UsuarioAutenticado usuario, Long idSesion, List<Long> idsComensales, boolean revisado) {
        SesionMesa sesion = sesionBloqueada(usuario, idSesion);
        if (!revisado && ReglasInactividad.revisar(sesion, reloj.instant())) {
            cuentas.revisarPendientesDeAntes(sesion, mesas.findById(sesion.getIdMesa()).orElseThrow().getNumero());
        }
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
        // Quien no estaba confirmado y ya había pedido: esos pedidos estaban retenidos y llegan ahora a la cocina.
        boolean liberaPedidos = pedidos.stream()
                .filter(id -> !deLaSesion.get(id).confirmado())
                .anyMatch(id -> !this.pedidos.findByIdComensalAndEstado(id, EstadoPedido.RECIBIDO).isEmpty());
        pedidos.forEach(id -> deLaSesion.get(id).confirmar(usuario.id(), ahora));
        llamados.personasConfirmadas(pedidos);
        sesion.registrarActividad(ahora);
        avisos.publishEvent(new AvisoTiempoReal.CambioEnMesa(sesion.getIdNegocio(), sesion.getId()));
        // Sus pedidos retenidos llegan ahora a la cocina.
        avisos.publishEvent(new AvisoTiempoReal.CambioEnCocina(sesion.getIdNegocio(), sesion.getId()));
        if (liberaPedidos) {
            avisos.publishEvent(new AvisoPush(sesion.getIdNegocio(), sesion.getId(), AvisoPush.Tipo.PEDIDO_NUEVO));
        }
        return respuesta(usuario, sesion);
    }

    /** La persona no está en la mesa: su lugar deja de valer de inmediato. */
    @Transactional
    public MesaPersonalResponse retirar(
            UsuarioAutenticado usuario, Long idSesion, Long idComensal, RetirarComensalRequest visto) {
        SesionMesa sesion = sesionBloqueada(usuario, idSesion);
        Comensal comensal = comensales.findById(idComensal)
                .filter(c -> c.getIdSesion().equals(sesion.getId()))
                .orElseThrow(() -> new RecursoNoEncontradoException("Esa persona no está en esta mesa."));
        // Otro mesero ya la quitó: no hay nada que comparar, se responde con la mesa como está.
        if (comensal.retirado()) {
            return respuesta(usuario, sesion);
        }
        // Con la mesa bloqueada nadie pide ni confirma mientras tanto. Si lo que vio el mesero en el
        // aviso ya no es así (su pantalla se actualiza cada 15 s), no se quita sin que lo vea.
        Totales actuales = totales(usuario, List.of(sesion.getId())).getOrDefault(comensal.getId(), Totales.CERO);
        if (actuales.pedido() != visto.totalPedido()
                || actuales.carrito() != visto.totalCarrito()
                || comensal.confirmado() != visto.confirmado()) {
            throw ConflictoException.montoDesactualizado(comensal.getNombre());
        }
        Instant ahora = reloj.instant();
        // Sus pedidos que la cocina nunca vio (estaba sin confirmar) se cancelan. Los de alguien ya
        // confirmado no se tocan: lo que se cocinó, se cobra.
        if (!comensal.confirmado()) {
            pedidos.findByIdComensalAndEstado(comensal.getId(), EstadoPedido.RECIBIDO)
                    .forEach(p -> p.cambiarEstado(EstadoPedido.CANCELADO, ahora));
        }
        // Lo que tenía en el carrito sin enviar se descarta: no llega a la cocina ni a la cuenta.
        items.deleteAll(items.findByIdComensalAndIdPedidoIsNullOrderByIdAsc(comensal.getId()));
        comensal.retirar(usuario.id(), ahora);
        llamados.descartarDe(comensal, ahora);
        sesion.registrarActividad(ahora);
        avisos.publishEvent(new AvisoTiempoReal.LugarTerminado(sesion.getIdNegocio(), sesion.getId(), comensal.getId()));
        avisos.publishEvent(new AvisoTiempoReal.CambioEnMesa(sesion.getIdNegocio(), sesion.getId()));
        return respuesta(usuario, sesion);
    }

    /**
     * Cierra la mesa. Los lugares de sus comensales dejan de valer. Si queda consumo sin pagar, pagos
     * por confirmar o pedidos sin entregar, responde 409 con la lista, salvo que el mesero confirme
     * que quiere cerrarla igual ({@code forzar}).
     */
    @Transactional
    public void cerrar(UsuarioAutenticado usuario, Long idSesion, boolean forzar) {
        SesionMesa sesion = sesionBloqueada(usuario, idSesion);
        if (!forzar) {
            cuentas.revisarCierre(sesion.getId());
        }
        Instant ahora = reloj.instant();
        // Los llamados sin resolver no impiden cerrar: quien cierra está en la mesa.
        llamados.descartarDeSesion(sesion.getId(), ahora);
        sesion.cerrar(usuario.id(), ahora);
        avisos.publishEvent(new AvisoTiempoReal.MesaTerminada(sesion.getIdNegocio(), sesion.getId()));
    }

    /**
     * La sesión de esa mesa, con la fila de la mesa bloqueada hasta el fin de la transacción: el
     * mismo bloqueo que toma un cliente al entrar (MesaService.unirse). Así, cerrar, confirmar,
     * quitar y entrar no se pisan entre sí. Se vuelve a leer la sesión después de bloquear, para no
     * trabajar sobre una copia de antes del bloqueo.
     */
    SesionMesa sesionBloqueada(UsuarioAutenticado usuario, Long idSesion) {
        SesionMesa sesion = sesiones.findByIdAndIdNegocio(idSesion, usuario.idNegocio())
                .orElseThrow(() -> new RecursoNoEncontradoException(SESION_NO_ENCONTRADA));
        mesas.bloquear(sesion.getIdMesa());
        em.refresh(sesion);
        if (!sesion.activa() || inactividad.abandonada(sesion, reloj.instant())) {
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
        List<Pedido> recibidos = pedidos.findByIdSesionInAndEstado(List.of(sesion.getId()), EstadoPedido.RECIBIDO);
        return respuesta(sesion, mesa, enLaMesa, recibidos, totales(usuario, List.of(sesion.getId())),
                enCocina(List.of(sesion.getId())).getOrDefault(sesion.getId(), List.of()),
                cuentas.cuentasDeMesas(List.of(sesion.getId())).get(sesion.getId()),
                llamados.activosDeMesas(List.of(sesion.getId())).getOrDefault(sesion.getId(), List.of()), reloj.instant());
    }

    /**
     * Por sesión, los pedidos que la cocina ve (de comensales confirmados, aunque después los hayan
     * quitado) y todavía no se entregaron. Unas pocas consultas en total.
     */
    private Map<Long, List<MesaPersonalResponse.PedidoEnCocina>> enCocina(List<Long> idsSesion) {
        if (idsSesion.isEmpty()) {
            return Map.of();
        }
        pedidos.flush();
        List<Pedido> activos = pedidos.findByIdSesionInAndEstadoInOrderByCreadoEnAscIdAsc(
                idsSesion, List.of(EstadoPedido.RECIBIDO, EstadoPedido.EN_PREPARACION, EstadoPedido.LISTO));
        if (activos.isEmpty()) {
            return Map.of();
        }
        Map<Long, Comensal> comensalesPorId = comensales.findByIdSesionInOrderByOrdenAsc(idsSesion).stream()
                .collect(Collectors.toMap(Comensal::getId, Function.identity()));
        Map<Long, List<LineaPedidoResponse>> lineas = items
                .findByIdPedidoInOrderByIdAsc(activos.stream().map(Pedido::getId).toList()).stream()
                .collect(Collectors.groupingBy(ItemPedido::getIdPedido,
                        Collectors.mapping(LineaPedidoResponse::de, Collectors.toList())));
        return activos.stream()
                .filter(p -> comensalesPorId.containsKey(p.getIdComensal()) && comensalesPorId.get(p.getIdComensal()).confirmado())
                .collect(Collectors.groupingBy(Pedido::getIdSesion, Collectors.mapping(
                        p -> new MesaPersonalResponse.PedidoEnCocina(p.getId(), p.getEstado(), p.getIdComensal(),
                                comensalesPorId.get(p.getIdComensal()).getNombre(), lineas.getOrDefault(p.getId(), List.of())),
                        Collectors.toList())));
    }

    /** Lo pedido y lo que está en el carrito de un comensal, en pesos. */
    private record Totales(long pedido, long carrito) {
        static final Totales CERO = new Totales(0, 0);
    }

    private Map<Long, Totales> totales(UsuarioAutenticado usuario, List<Long> idsSesion) {
        if (idsSesion.isEmpty()) {
            return Map.of();
        }
        items.flush();
        return items.totalesPorComensal(usuario.idNegocio(), idsSesion).stream()
                .collect(Collectors.toMap(
                        f -> ((Number) f[0]).longValue(),
                        f -> new Totales(((Number) f[1]).longValue(), ((Number) f[2]).longValue())));
    }

    private static MesaPersonalResponse respuesta(
            SesionMesa sesion,
            Mesa mesa,
            List<Comensal> enLaMesa,
            List<Pedido> recibidos,
            Map<Long, Totales> totales,
            List<MesaPersonalResponse.PedidoEnCocina> enCocina,
            CuentaMesaResponse cuenta,
            List<MesaPersonalResponse.Llamado> llamadosActivos,
            Instant ahora) {
        // Pedidos que esperan al mesero: recibidos de alguien que está en la mesa sin confirmar.
        Set<Long> sinConfirmar = enLaMesa.stream()
                .filter(c -> !c.confirmado())
                .map(Comensal::getId)
                .collect(Collectors.toSet());
        int pedidosPorConfirmar = (int) recibidos.stream().filter(p -> sinConfirmar.contains(p.getIdComensal())).count();
        return new MesaPersonalResponse(
                sesion.getId(),
                mesa.getNumero(),
                sesion.getEstado(),
                sesion.getAbiertaEn(),
                sesion.getUltimaActividadEn(),
                ReglasInactividad.revisar(sesion, ahora),
                (int) enLaMesa.stream().filter(c -> !c.confirmado()).count(),
                pedidosPorConfirmar,
                enLaMesa.stream()
                        .map(c -> {
                            Totales t = totales.getOrDefault(c.getId(), Totales.CERO);
                            return new MesaPersonalResponse.Comensal(
                                    c.getId(), c.getNombre(), c.getOrden(), c.confirmado(), t.pedido(), t.carrito(), c.sinCelular());
                        })
                        .toList(),
                enCocina,
                cuenta,
                llamadosActivos);
    }
}
