package com.sant1sz.parche.service;

import com.sant1sz.parche.config.ComensalActual;
import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.CuentaComensalResponse;
import com.sant1sz.parche.dto.CuentaMesaResponse;
import com.sant1sz.parche.dto.LineaCuentaResponse;
import com.sant1sz.parche.dto.PagoRequest;
import com.sant1sz.parche.exception.CierreConPendientesException;
import com.sant1sz.parche.exception.ConflictoException;
import com.sant1sz.parche.exception.DatoInvalidoException;
import com.sant1sz.parche.exception.PendientesDeAntesException;
import com.sant1sz.parche.exception.RecursoNoEncontradoException;
import com.sant1sz.parche.model.Comensal;
import com.sant1sz.parche.model.EstadoPago;
import com.sant1sz.parche.model.EstadoPedido;
import com.sant1sz.parche.model.EstadoSesion;
import com.sant1sz.parche.model.ItemPedido;
import com.sant1sz.parche.model.Negocio;
import com.sant1sz.parche.model.Pago;
import com.sant1sz.parche.model.PagoComensal;
import com.sant1sz.parche.model.PagoRechazado;
import com.sant1sz.parche.model.QrPago;
import com.sant1sz.parche.model.Pedido;
import com.sant1sz.parche.model.SesionMesa;
import com.sant1sz.parche.repository.ComensalRepository;
import com.sant1sz.parche.repository.ItemPedidoRepository;
import com.sant1sz.parche.repository.MesaRepository;
import com.sant1sz.parche.repository.NegocioRepository;
import com.sant1sz.parche.repository.PagoComensalRepository;
import com.sant1sz.parche.repository.PagoRechazadoRepository;
import com.sant1sz.parche.repository.PagoRepository;
import com.sant1sz.parche.repository.PedidoRepository;
import com.sant1sz.parche.repository.QrPagoRepository;
import com.sant1sz.parche.repository.SesionMesaRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La cuenta dividida de una mesa y sus pagos.
 *
 * <p>La parte de cada persona es lo que consumió: sus pedidos que la cocina vio (comensal confirmado) y
 * no se cancelaron, con el precio fijado al pedir. El carrito no cuenta. Quien el mesero quitó sigue
 * teniendo su parte: lo que se cocinó, se cobra.
 *
 * <p>Un pago cubre una o varias partes, y cada persona queda cubierta por un solo pago (la base lo
 * garantiza). La app no verifica transferencias: el comensal avisa (AVISADO) y el mesero confirma
 * (CONFIRMADO) o marca "No llegó", que lo pasa al historial (V5) y deja esas partes sin pagar.
 *
 * <p>Cada cambio bloquea la fila de la mesa, como los pedidos: dos personas no pagan la misma parte.
 */
@Service
public class CuentaService {

    /** Propina sugerida: el 10 %, redondeado a $100. */
    public static final int PROPINA_SUGERIDA_PORCENTAJE = 10;
    /** Tope de la propina: el 30 % del monto o $10.000, lo que sea mayor. Evita un cero de más por error. */
    public static final int PROPINA_TOPE_PORCENTAJE = 30;
    public static final long PROPINA_TOPE_MINIMO = 10_000;

    private static final List<EstadoPedido> NO_CANCELADOS =
            List.of(EstadoPedido.RECIBIDO, EstadoPedido.EN_PREPARACION, EstadoPedido.LISTO, EstadoPedido.ENTREGADO);
    private static final List<EstadoPedido> SIN_ENTREGAR =
            List.of(EstadoPedido.RECIBIDO, EstadoPedido.EN_PREPARACION, EstadoPedido.LISTO);

    private final SesionMesaRepository sesiones;
    private final ComensalRepository comensales;
    private final PedidoRepository pedidos;
    private final ItemPedidoRepository items;
    private final PagoRepository pagos;
    private final PagoComensalRepository pagosComensal;
    private final PagoRechazadoRepository rechazados;
    private final NegocioRepository negocios;
    private final QrPagoRepository qrs;
    private final MesaRepository mesas;
    private final EntityManager em;
    private final ApplicationEventPublisher avisos;
    private final Clock reloj;

    public CuentaService(
            SesionMesaRepository sesiones,
            ComensalRepository comensales,
            PedidoRepository pedidos,
            ItemPedidoRepository items,
            PagoRepository pagos,
            PagoComensalRepository pagosComensal,
            PagoRechazadoRepository rechazados,
            NegocioRepository negocios,
            QrPagoRepository qrs,
            MesaRepository mesas,
            EntityManager em,
            ApplicationEventPublisher avisos,
            Clock reloj) {
        this.sesiones = sesiones;
        this.comensales = comensales;
        this.pedidos = pedidos;
        this.items = items;
        this.pagos = pagos;
        this.pagosComensal = pagosComensal;
        this.rechazados = rechazados;
        this.negocios = negocios;
        this.qrs = qrs;
        this.mesas = mesas;
        this.em = em;
        this.avisos = avisos;
        this.reloj = reloj;
    }

    /** Tope de la propina para un monto. */
    public static long propinaMaxima(long monto) {
        return Math.max(monto * PROPINA_TOPE_PORCENTAJE / 100, PROPINA_TOPE_MINIMO);
    }

    // ---------------------------------------------------------------------------------------------
    // El cálculo: lo mismo para el comensal, el mesero y el cierre

    /** Lo de una sesión: cada comensal con su consumo y sus líneas, y los pagos que la cubren. */
    private record Estado(
            List<Comensal> comensales,
            Map<Long, Long> consumo,
            Map<Long, List<LineaCuentaResponse>> lineas,
            Map<Long, Pago> cobertura,
            Map<Long, List<Long>> cubiertosPorPago,
            List<Pago> pagos,
            List<PagoRechazado> rechazados,
            int pedidosSinEntregar) {

        long consumoDe(Long idComensal) {
            return consumo.getOrDefault(idComensal, 0L);
        }

        /** Las personas que tienen parte: las de la mesa y, de las que el mesero quitó, las que consumieron. */
        List<Comensal> conParte() {
            return comensales.stream().filter(c -> !c.retirado() || consumoDe(c.getId()) > 0).toList();
        }

        String nombre(Long idComensal) {
            return comensales.stream().filter(c -> c.getId().equals(idComensal)).map(Comensal::getNombre).findFirst().orElse("");
        }
    }

    private Map<Long, Estado> estados(List<Long> idsSesion) {
        if (idsSesion.isEmpty()) {
            return Map.of();
        }
        items.flush();
        Map<Long, List<Comensal>> porSesion = comensales.findByIdSesionInOrderByOrdenAsc(idsSesion).stream()
                .collect(Collectors.groupingBy(Comensal::getIdSesion));
        Map<Long, Comensal> comensalPorId = porSesion.values().stream().flatMap(List::stream)
                .collect(Collectors.toMap(Comensal::getId, Function.identity()));
        List<Pedido> vigentes = pedidos.findByIdSesionInAndEstadoInOrderByCreadoEnAscIdAsc(idsSesion, NO_CANCELADOS);
        // Solo lo que la cocina vio: pedidos de comensales confirmados.
        Map<Long, Pedido> cobrables = vigentes.stream()
                .filter(p -> comensalPorId.containsKey(p.getIdComensal()) && comensalPorId.get(p.getIdComensal()).confirmado())
                .collect(Collectors.toMap(Pedido::getId, Function.identity()));
        Map<Long, Map<Long, Long>> consumo = new HashMap<>();
        Map<Long, Map<Long, List<LineaCuentaResponse>>> lineas = new HashMap<>();
        for (ItemPedido item : items.findByIdSesionInAndIdPedidoIsNotNullOrderByIdAsc(idsSesion)) {
            if (!cobrables.containsKey(item.getIdPedido())) {
                continue;
            }
            long subtotal = item.getPrecioUnitario() * item.getCantidad();
            consumo.computeIfAbsent(item.getIdSesion(), k -> new HashMap<>()).merge(item.getIdComensal(), subtotal, Long::sum);
            lineas.computeIfAbsent(item.getIdSesion(), k -> new HashMap<>())
                    .computeIfAbsent(item.getIdComensal(), k -> new ArrayList<>())
                    .add(new LineaCuentaResponse(item.getCantidad(), item.getNombreProducto(), subtotal));
        }
        Map<Long, List<Pago>> pagosPorSesion = pagos.findByIdSesionInOrderByIdAsc(idsSesion).stream()
                .collect(Collectors.groupingBy(Pago::getIdSesion));
        Map<Long, Pago> pagoPorId = pagosPorSesion.values().stream().flatMap(List::stream)
                .collect(Collectors.toMap(Pago::getId, Function.identity()));
        Map<Long, List<PagoComensal>> coberturasPorSesion = pagosComensal.findByIdSesionIn(idsSesion).stream()
                .collect(Collectors.groupingBy(PagoComensal::getIdSesion));
        Map<Long, List<PagoRechazado>> rechazadosPorSesion = rechazados.findByIdSesionInOrderByRechazadoEnAsc(idsSesion).stream()
                .collect(Collectors.groupingBy(PagoRechazado::getIdSesion));
        Map<Long, Long> sinEntregar = cobrables.values().stream()
                .filter(p -> SIN_ENTREGAR.contains(p.getEstado()))
                .collect(Collectors.groupingBy(Pedido::getIdSesion, Collectors.counting()));

        Map<Long, Estado> resultado = new HashMap<>();
        for (Long idSesion : idsSesion) {
            Map<Long, Pago> cobertura = new HashMap<>();
            Map<Long, List<Long>> cubiertos = new HashMap<>();
            for (PagoComensal pc : coberturasPorSesion.getOrDefault(idSesion, List.of())) {
                cobertura.put(pc.getIdComensal(), pagoPorId.get(pc.getIdPago()));
                cubiertos.computeIfAbsent(pc.getIdPago(), k -> new ArrayList<>()).add(pc.getIdComensal());
            }
            resultado.put(idSesion, new Estado(
                    porSesion.getOrDefault(idSesion, List.of()),
                    consumo.getOrDefault(idSesion, Map.of()),
                    lineas.getOrDefault(idSesion, Map.of()),
                    cobertura,
                    cubiertos,
                    pagosPorSesion.getOrDefault(idSesion, List.of()),
                    rechazadosPorSesion.getOrDefault(idSesion, List.of()),
                    sinEntregar.getOrDefault(idSesion, 0L).intValue()));
        }
        return resultado;
    }

    private Estado estado(Long idSesion) {
        return estados(List.of(idSesion)).get(idSesion);
    }

    // ---------------------------------------------------------------------------------------------
    // El comensal

    @Transactional(readOnly = true)
    public CuentaComensalResponse cuenta(ComensalActual actual) {
        SesionMesa sesion = sesiones.findById(actual.idSesion()).orElseThrow();
        Estado e = estado(actual.idSesion());
        List<CuentaComensalResponse.Parte> partes = e.conParte().stream()
                .map(c -> {
                    Pago pago = e.cobertura().get(c.getId());
                    CuentaComensalResponse.Cobertura cobertura = pago == null ? null : new CuentaComensalResponse.Cobertura(
                            pago.getId(), pago.getEstado(), pago.getMetodo(), pago.getIdComensalPagador(),
                            e.nombre(pago.getIdComensalPagador()));
                    return new CuentaComensalResponse.Parte(c.getId(), c.getNombre(), c.getOrden(),
                            c.getId().equals(actual.idComensal()), c.retirado(), e.consumoDe(c.getId()),
                            e.lineas().getOrDefault(c.getId(), List.of()), cobertura);
                })
                .toList();
        Totales t = totales(e);
        Negocio negocio = negocios.findById(actual.idNegocio()).orElseThrow();
        boolean tieneQr = qrs.existsById(actual.idNegocio());
        CuentaComensalResponse.Breb breb = negocio.getBrebLlave() == null && !tieneQr
                ? null
                : new CuentaComensalResponse.Breb(negocio.getBrebLlave(), negocio.getBrebTitular(), tieneQr);
        return new CuentaComensalResponse(sesion.getEstado(), actual.idComensal(), actual.negocio().demo(), partes,
                t.total(), t.pagado(), t.porConfirmar(), t.pendiente(), breb);
    }

    /** "Pedir la cuenta": la mesa deja de pedir y el mesero lo ve. Si ya estaba pedida, no cambia nada. */
    @Transactional
    public void pedirCuenta(ComensalActual actual) {
        mesas.bloquear(actual.idMesa());
        SesionMesa sesion = sesiones.findById(actual.idSesion()).filter(SesionMesa::activa)
                .orElseThrow(ConflictoException::mesaCerrada);
        exigirConfirmado(actual);
        if (sesion.getEstado() == EstadoSesion.ABIERTA) {
            sesion.pedirCuenta(reloj.instant());
            avisarCambio(sesion);
        }
    }

    /** El comensal paga unas partes (la suya, la de otros o ambas) y avisa: el mesero confirma después. */
    @Transactional
    public void pagar(ComensalActual actual, PagoRequest solicitud) {
        mesas.bloquear(actual.idMesa());
        SesionMesa sesion = sesiones.findById(actual.idSesion()).filter(SesionMesa::activa)
                .orElseThrow(ConflictoException::mesaCerrada);
        exigirConfirmado(actual);
        long monto = validarPartes(estado(sesion.getId()), solicitud);
        Pago pago = pagos.save(Pago.avisado(sesion.getIdNegocio(), sesion.getId(), actual.idComensal(), monto,
                solicitud.propina(), solicitud.metodo(), reloj.instant()));
        cubrir(pago, solicitud.comensales());
        sesion.registrarActividad(reloj.instant());
        avisarCambio(sesion);
        avisos.publishEvent(new AvisoPush(sesion.getIdNegocio(), sesion.getId(), AvisoPush.Tipo.PAGO_POR_CONFIRMAR));
    }

    /** Quien entró a la mesa y el mesero no ha confirmado no pide la cuenta ni avisa pagos. */
    private void exigirConfirmado(ComensalActual actual) {
        if (!comensales.findById(actual.idComensal()).map(Comensal::confirmado).orElse(false)) {
            throw ConflictoException.sinConfirmar();
        }
    }

    /** La imagen del QR de Bre-B del negocio de la mesa. */
    @Transactional(readOnly = true)
    public QrPago qr(Long idNegocio) {
        return qrs.findById(idNegocio).orElseThrow(() -> new RecursoNoEncontradoException("Este negocio no tiene QR de Bre-B."));
    }

    /** Si el comensal ya está cubierto por un pago: entonces no puede pedir más. */
    @Transactional(readOnly = true)
    public boolean cubierto(Long idComensal) {
        return pagosComensal.existsByIdIdComensal(idComensal);
    }

    // ---------------------------------------------------------------------------------------------
    // El mesero

    /** La cuenta de cada una de estas sesiones, para la lista de mesas. */
    @Transactional(readOnly = true)
    public Map<Long, CuentaMesaResponse> cuentasDeMesas(List<Long> idsSesion) {
        Map<Long, CuentaMesaResponse> resultado = new HashMap<>();
        estados(idsSesion).forEach((idSesion, e) -> resultado.put(idSesion, cuentaDeMesa(e)));
        return resultado;
    }

    private static CuentaMesaResponse cuentaDeMesa(Estado e) {
        List<CuentaMesaResponse.Parte> partes = e.conParte().stream()
                .filter(c -> e.consumoDe(c.getId()) > 0)
                .map(c -> {
                    Pago pago = e.cobertura().get(c.getId());
                    CuentaMesaResponse.EstadoParte estado = pago == null ? CuentaMesaResponse.EstadoParte.SIN_PAGAR
                            : pago.getEstado() == EstadoPago.CONFIRMADO ? CuentaMesaResponse.EstadoParte.PAGADO
                            : CuentaMesaResponse.EstadoParte.POR_CONFIRMAR;
                    return new CuentaMesaResponse.Parte(c.getId(), c.getNombre(), c.retirado(), e.consumoDe(c.getId()), estado);
                })
                .toList();
        List<CuentaMesaResponse.PagoMesa> pagosMesa = e.pagos().stream()
                .map(p -> new CuentaMesaResponse.PagoMesa(p.getId(), p.getEstado(), p.getMetodo(), e.nombre(p.getIdComensalPagador()),
                        e.cubiertosPorPago().getOrDefault(p.getId(), List.of()).stream().map(e::nombre).toList(),
                        p.getMonto(), p.getPropina(), p.getAvisadoEn()))
                .toList();
        List<CuentaMesaResponse.Rechazado> rechazadosMesa = e.rechazados().stream()
                .map(r -> new CuentaMesaResponse.Rechazado(e.nombre(r.getIdComensalPagador()),
                        r.getIdsComensales().stream().map(e::nombre).toList(), r.getMonto(), r.getMetodo(), r.getRechazadoEn()))
                .toList();
        Totales t = totales(e);
        return new CuentaMesaResponse(t.total(), t.pagado(), t.porConfirmar(), t.pendiente(),
                t.total() > 0 && t.pagado() == t.total(), partes, pagosMesa, rechazadosMesa);
    }

    /** El mesero recibió el dinero de un pago avisado. Confirmar dos veces no es un error. */
    @Transactional
    public Long confirmar(UsuarioAutenticado usuario, Long idPago) {
        Pago pago = pagoBloqueado(usuario, idPago);
        if (pago.getEstado() == EstadoPago.AVISADO) {
            pago.confirmar(usuario.id(), reloj.instant());
            avisarCambio(sesiones.findById(pago.getIdSesion()).orElseThrow());
        }
        return pago.getIdSesion();
    }

    /** "No llegó": el pago pasa al historial (V5) y sus partes vuelven a "Sin pagar". */
    @Transactional
    public Long rechazar(UsuarioAutenticado usuario, Long idPago) {
        Pago pago = pagoBloqueado(usuario, idPago);
        if (pago.getEstado() == EstadoPago.CONFIRMADO) {
            throw ConflictoException.pagoYaConfirmado();
        }
        List<PagoComensal> cubiertos = pagosComensal.findByIdIdPago(pago.getId());
        rechazados.save(new PagoRechazado(pago, cubiertos.stream().map(PagoComensal::getIdComensal).toList(),
                usuario.id(), reloj.instant()));
        pagosComensal.deleteAll(cubiertos);
        pagos.delete(pago);
        avisarCambio(sesiones.findById(pago.getIdSesion()).orElseThrow());
        return pago.getIdSesion();
    }

    /**
     * El mesero cobra directamente unas partes (efectivo, datáfono o una transferencia que ya vio). También
     * en una sesión cerrada con saldo pendiente ("Saldos pendientes"), salvo que el dueño lo haya dado por
     * perdido.
     */
    @Transactional
    public void registrar(UsuarioAutenticado usuario, Long idSesion, PagoRequest solicitud) {
        SesionMesa sesion = sesionDelNegocio(usuario, idSesion);
        mesas.bloquear(sesion.getIdMesa());
        em.refresh(sesion);
        if (sesion.saldoPerdido()) {
            throw ConflictoException.saldoPerdido();
        }
        long monto = validarPartes(estado(sesion.getId()), solicitud);
        Pago pago = pagos.save(Pago.confirmado(sesion.getIdNegocio(), sesion.getId(), solicitud.comensales().getFirst(),
                monto, solicitud.propina(), solicitud.metodo(), usuario.id(), reloj.instant()));
        cubrir(pago, solicitud.comensales());
        if (sesion.activa()) {
            sesion.registrarActividad(reloj.instant());
        }
        avisarCambio(sesion);
    }

    /**
     * "Dar por perdido" (solo el dueño): lo que falta por cobrar de una sesión cerrada deja de esperarse y
     * sale de "Saldos pendientes", con quién lo hizo, cuándo y cuánto era. Lleva el monto que vio el dueño:
     * si cambió (alguien registró un pago mientras tanto), responde 409. Con pagos por confirmar, tampoco:
     * primero se confirman o se marcan "No llegó".
     */
    @Transactional
    public void darPorPerdido(UsuarioAutenticado usuario, Long idSesion, long montoVisto) {
        SesionMesa sesion = sesionDelNegocio(usuario, idSesion);
        mesas.bloquear(sesion.getIdMesa());
        em.refresh(sesion);
        if (sesion.activa()) {
            throw ConflictoException.mesaAbierta(mesas.findById(sesion.getIdMesa()).orElseThrow().getNumero());
        }
        if (sesion.saldoPerdido()) {
            throw ConflictoException.sinSaldo();
        }
        Totales t = totales(estado(sesion.getId()));
        if (t.porConfirmar() > 0) {
            throw ConflictoException.saldoConPagosPorConfirmar();
        }
        if (t.pendiente() <= 0) {
            throw ConflictoException.sinSaldo();
        }
        if (t.pendiente() != montoVisto) {
            throw ConflictoException.cuentaDesactualizada();
        }
        sesion.darSaldoPorPerdido(usuario.id(), t.pendiente(), reloj.instant());
        avisarCambio(sesion);
    }

    /** "Reabrir la cuenta": la mesa vuelve a poder pedir (quien ya está cubierto, no). */
    @Transactional
    public void reabrir(UsuarioAutenticado usuario, Long idSesion) {
        SesionMesa sesion = sesionDelNegocio(usuario, idSesion);
        mesas.bloquear(sesion.getIdMesa());
        if (sesion.getEstado() != EstadoSesion.CUENTA_PEDIDA) {
            throw new ConflictoException("CUENTA_NO_PEDIDA", "La cuenta de esta mesa no está pedida.");
        }
        sesion.reabrirCuenta(reloj.instant());
        avisarCambio(sesion);
    }

    /**
     * Antes de cerrar: si queda consumo sin pagar, pagos por confirmar o pedidos sin entregar, lanza
     * {@link CierreConPendientesException} con la lista. La mesa ya está bloqueada por quien llama.
     */
    @Transactional(readOnly = true)
    public void revisarCierre(Long idSesion) {
        Pendientes p = pendientes(estado(idSesion));
        if (p.hay()) {
            throw new CierreConPendientesException(p.sinPagar(), p.porConfirmar(), p.sinEntregar());
        }
    }

    /**
     * De estas sesiones, las que tienen plata pendiente: consumo sin pagar o pagos por confirmar. Una
     * sesión así no se cierra sola por inactividad (ver {@link InactividadService}). Los pedidos sin
     * entregar no cuentan aquí: si todo está pagado y nadie tocó "Entregado", la mesa no debe quedar
     * abierta para siempre. Siguen en la lista del mesero al cerrar ({@link #revisarCierre}); y un
     * pedido sin entregar y sin pagar ya cuenta como consumo sin pagar.
     */
    @Transactional(readOnly = true)
    public Set<Long> conPendientes(Collection<Long> idsSesion) {
        return estados(List.copyOf(idsSesion)).entrySet().stream()
                .filter(entrada -> pendientes(entrada.getValue()).dePlata())
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    /**
     * Antes de confirmar a alguien (o de abrir la mesa) en una mesa que lleva más de 2 horas sin actividad:
     * si tiene algo pendiente, lanza {@link PendientesDeAntesException} con la lista. La mesa ya está
     * bloqueada por quien llama.
     */
    @Transactional(readOnly = true)
    public void revisarPendientesDeAntes(SesionMesa sesion, int numeroMesa) {
        Pendientes p = pendientes(estado(sesion.getId()));
        if (p.hay()) {
            throw new PendientesDeAntesException(sesion.getId(), numeroMesa, p.sinPagar(), p.porConfirmar(), p.sinEntregar());
        }
    }

    /** De estas sesiones, las que tienen algo pendiente de los que se revisan al cerrar (también sin entregar). */
    @Transactional(readOnly = true)
    public Set<Long> conPendientesDeCierre(Collection<Long> idsSesion) {
        return estados(List.copyOf(idsSesion)).entrySet().stream()
                .filter(entrada -> pendientes(entrada.getValue()).hay())
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    private record Pendientes(List<CierreConPendientesException.SinPagar> sinPagar, int porConfirmar, int sinEntregar) {

        boolean hay() {
            return dePlata() || sinEntregar > 0;
        }

        boolean dePlata() {
            return !sinPagar.isEmpty() || porConfirmar > 0;
        }
    }

    private static Pendientes pendientes(Estado e) {
        List<CierreConPendientesException.SinPagar> sinPagar = e.conParte().stream()
                .filter(c -> e.consumoDe(c.getId()) > 0 && !e.cobertura().containsKey(c.getId()))
                .map(c -> new CierreConPendientesException.SinPagar(c.getNombre(), e.consumoDe(c.getId())))
                .toList();
        int porConfirmar = (int) e.pagos().stream().filter(p -> p.getEstado() == EstadoPago.AVISADO).count();
        return new Pendientes(sinPagar, porConfirmar, e.pedidosSinEntregar());
    }

    // ---------------------------------------------------------------------------------------------

    private record Totales(long total, long pagado, long porConfirmar, long pendiente) {
    }

    private static Totales totales(Estado e) {
        long total = 0;
        long pagado = 0;
        long porConfirmar = 0;
        for (Comensal c : e.conParte()) {
            long consumo = e.consumoDe(c.getId());
            total += consumo;
            Pago pago = e.cobertura().get(c.getId());
            if (pago != null && pago.getEstado() == EstadoPago.CONFIRMADO) {
                pagado += consumo;
            } else if (pago != null) {
                porConfirmar += consumo;
            }
        }
        return new Totales(total, pagado, porConfirmar, total - pagado - porConfirmar);
    }

    /**
     * Las partes que cubre un pago: personas de la mesa, con consumo, que nadie ha pagado, y cuya suma
     * es la que vio quien paga. La propina, entre 0 y su tope. Devuelve el monto.
     */
    private static long validarPartes(Estado e, PagoRequest solicitud) {
        Set<Long> pedidas = new LinkedHashSet<>(solicitud.comensales());
        if (solicitud.comensales().size() != pedidas.size()) {
            throw new DatoInvalidoException("comensales", "Cada persona va una sola vez.");
        }
        long monto = 0;
        for (Long id : pedidas) {
            Comensal comensal = e.comensales().stream().filter(c -> c.getId().equals(id)).findFirst()
                    .orElseThrow(() -> new DatoInvalidoException("comensales", "Esa persona no está en esta mesa."));
            if (e.cobertura().containsKey(id)) {
                throw ConflictoException.parteYaPagada(comensal.getNombre());
            }
            long consumo = e.consumoDe(id);
            if (consumo <= 0) {
                throw new DatoInvalidoException("comensales", comensal.getNombre() + " no tiene nada por pagar.");
            }
            monto += consumo;
        }
        if (monto != solicitud.montoVisto()) {
            throw ConflictoException.cuentaDesactualizada();
        }
        long tope = propinaMaxima(monto);
        if (solicitud.propina() > tope) {
            throw new DatoInvalidoException("propina", "La propina puede ser hasta " + pesos(tope) + ".");
        }
        return monto;
    }

    private void cubrir(Pago pago, List<Long> idsComensales) {
        pagosComensal.saveAll(idsComensales.stream().distinct().map(id -> new PagoComensal(pago, id)).toList());
    }

    private Pago pagoBloqueado(UsuarioAutenticado usuario, Long idPago) {
        Pago pago = pagos.findById(idPago)
                .filter(p -> p.getIdNegocio().equals(usuario.idNegocio()))
                .orElseThrow(() -> new RecursoNoEncontradoException("No encontramos ese pago."));
        SesionMesa sesion = sesiones.findById(pago.getIdSesion()).orElseThrow();
        mesas.bloquear(sesion.getIdMesa());
        // Releído con la mesa bloqueada: otro mesero pudo confirmarlo o rechazarlo mientras tanto.
        try {
            em.refresh(pago);
        } catch (EntityNotFoundException yaNoExiste) {
            throw new RecursoNoEncontradoException("Ese pago ya no existe: otro mesero lo marcó como \"No llegó\".");
        }
        return pago;
    }

    private SesionMesa sesionDelNegocio(UsuarioAutenticado usuario, Long idSesion) {
        return sesiones.findById(idSesion)
                .filter(s -> s.getIdNegocio().equals(usuario.idNegocio()))
                .orElseThrow(() -> new RecursoNoEncontradoException("No encontramos esa mesa abierta."));
    }

    private void avisarCambio(SesionMesa sesion) {
        avisos.publishEvent(new AvisoTiempoReal.CambioEnMesa(sesion.getIdNegocio(), sesion.getId()));
    }

    /** "$18.000". */
    private static String pesos(long monto) {
        return "$" + String.format(Locale.forLanguageTag("es-CO"), "%,d", monto).replace(',', '.');
    }
}
