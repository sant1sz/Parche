package com.sant1sz.parche.service;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.ItemCarritoRequest;
import com.sant1sz.parche.dto.MenuComensalResponse;
import com.sant1sz.parche.dto.MesaDelLocalResponse;
import com.sant1sz.parche.dto.MesaPersonalResponse;
import com.sant1sz.parche.exception.ConflictoException;
import com.sant1sz.parche.exception.DatoInvalidoException;
import com.sant1sz.parche.exception.RecursoNoEncontradoException;
import com.sant1sz.parche.model.Comensal;
import com.sant1sz.parche.model.EstadoSesion;
import com.sant1sz.parche.model.ItemPedido;
import com.sant1sz.parche.model.Mesa;
import com.sant1sz.parche.model.Pedido;
import com.sant1sz.parche.model.Producto;
import com.sant1sz.parche.model.SesionMesa;
import com.sant1sz.parche.repository.ComensalRepository;
import com.sant1sz.parche.repository.ItemPedidoRepository;
import com.sant1sz.parche.repository.MesaRepository;
import com.sant1sz.parche.repository.PagoComensalRepository;
import com.sant1sz.parche.repository.PedidoRepository;
import com.sant1sz.parche.repository.ProductoRepository;
import com.sant1sz.parche.repository.SesionMesaRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El modo mesero: atender a quien no tiene celular (o no quiere usarlo). El mesero abre una mesa sin
 * que nadie escanee, agrega personas con su nombre y pide por cualquier persona confirmada de la mesa,
 * con las mismas reglas que cuando pide ella. Todo se limita al negocio de quien tiene la sesión.
 */
@Service
public class MeseroService {

    /** "Ana (2)": el sufijo de una parte aparte. */
    private static final Pattern SUFIJO_DE_PARTE = Pattern.compile(" \\((\\d+)\\)$");

    private final MesaRepository mesas;
    private final SesionMesaRepository sesiones;
    private final ComensalRepository comensales;
    private final ProductoRepository productos;
    private final PedidoRepository pedidos;
    private final ItemPedidoRepository items;
    private final PagoComensalRepository pagosComensal;
    private final MesaService mesaService;
    private final MesasPersonalService mesasPersonal;
    private final CuentaService cuentas;
    private final PedidosComensalService pedidosComensal;
    private final InactividadService inactividad;
    private final ApplicationEventPublisher avisos;
    private final Clock reloj;

    public MeseroService(
            MesaRepository mesas,
            SesionMesaRepository sesiones,
            ComensalRepository comensales,
            ProductoRepository productos,
            PedidoRepository pedidos,
            ItemPedidoRepository items,
            PagoComensalRepository pagosComensal,
            MesaService mesaService,
            MesasPersonalService mesasPersonal,
            CuentaService cuentas,
            PedidosComensalService pedidosComensal,
            InactividadService inactividad,
            ApplicationEventPublisher avisos,
            Clock reloj) {
        this.mesas = mesas;
        this.sesiones = sesiones;
        this.comensales = comensales;
        this.productos = productos;
        this.pedidos = pedidos;
        this.items = items;
        this.pagosComensal = pagosComensal;
        this.mesaService = mesaService;
        this.mesasPersonal = mesasPersonal;
        this.cuentas = cuentas;
        this.pedidosComensal = pedidosComensal;
        this.inactividad = inactividad;
        this.avisos = avisos;
        this.reloj = reloj;
    }

    // ---------------------------------------------------------------------------------------------
    // Abrir mesa

    /** Las mesas activas del negocio, por número, con si están libres (sin una sesión vigente). */
    @Transactional(readOnly = true)
    public List<MesaDelLocalResponse> mesasDelLocal(UsuarioAutenticado usuario) {
        List<SesionMesa> sinCerrar = sesiones.findByIdNegocioAndEstadoNotOrderByAbiertaEnAsc(usuario.idNegocio(), EstadoSesion.CERRADA);
        Instant ahora = reloj.instant();
        Set<Long> abandonadas = inactividad.abandonadas(sinCerrar, ahora);
        Map<Long, SesionMesa> vigentePorMesa = sinCerrar.stream()
                .filter(s -> !abandonadas.contains(s.getId()))
                .collect(Collectors.toMap(SesionMesa::getIdMesa, Function.identity()));
        // Solo las que llevan más de 2 horas quietas cuestan el cálculo de sus pendientes.
        List<Long> paraRevisar = vigentePorMesa.values().stream()
                .filter(s -> ReglasInactividad.revisar(s, ahora))
                .map(SesionMesa::getId)
                .toList();
        Set<Long> conPendientes = paraRevisar.isEmpty() ? Set.of() : cuentas.conPendientesDeCierre(paraRevisar);
        return mesas.findByNegocioIdAndActivaTrueOrderByNumeroAsc(usuario.idNegocio()).stream()
                .map(m -> {
                    SesionMesa vigente = vigentePorMesa.get(m.getId());
                    return new MesaDelLocalResponse(m.getId(), m.getNumero(), vigente == null,
                            vigente == null ? null : vigente.getId(), vigente != null && conPendientes.contains(vigente.getId()));
                })
                .toList();
    }

    /**
     * Abre una mesa sin que nadie escanee (por ejemplo, un grupo sin celulares). Si la mesa ya tiene
     * una sesión vigente responde 409; si la que tenía estaba abandonada, la cierra como al escanear.
     */
    @Transactional
    public MesaPersonalResponse abrir(UsuarioAutenticado usuario, Long idMesa) {
        Mesa mesa = mesas.findById(idMesa)
                .filter(m -> m.getNegocio().getId().equals(usuario.idNegocio()) && m.isActiva())
                .orElseThrow(() -> new RecursoNoEncontradoException("No encontramos esa mesa."));
        mesas.bloquear(mesa.getId());
        Instant ahora = reloj.instant();
        SesionMesa vigente = mesaService.sesionVigenteBloqueada(mesa.getId(), ahora);
        if (vigente != null) {
            // Con pendientes de antes, la lista: el mesero decide si cierra la anterior para abrirla.
            if (ReglasInactividad.revisar(vigente, ahora)) {
                cuentas.revisarPendientesDeAntes(vigente, mesa.getNumero());
            }
            throw ConflictoException.mesaOcupada(mesa.getNumero());
        }
        SesionMesa sesion = sesiones.saveAndFlush(SesionMesa.abiertaPorMesero(usuario.idNegocio(), mesa.getId(), usuario.id(), ahora));
        avisos.publishEvent(new AvisoTiempoReal.CambioEnMesa(sesion.getIdNegocio(), sesion.getId()));
        return mesasPersonal.mesa(usuario, sesion.getId());
    }

    // ---------------------------------------------------------------------------------------------
    // Agregar persona

    /** Agrega a la mesa a alguien sin celular, con su nombre. Nace confirmada: el mesero la vio en la mesa. */
    @Transactional
    public MesaPersonalResponse agregar(UsuarioAutenticado usuario, Long idSesion, String nombre) {
        SesionMesa sesion = mesasPersonal.sesionBloqueada(usuario, idSesion);
        Instant ahora = reloj.instant();
        agregarPersona(usuario, sesion, MesaService.limpiarNombreDeOtro(nombre), ahora);
        sesion.registrarActividad(ahora);
        avisos.publishEvent(new AvisoTiempoReal.CambioEnMesa(sesion.getIdNegocio(), sesion.getId()));
        return mesasPersonal.mesa(usuario, sesion.getId());
    }

    private Comensal agregarPersona(UsuarioAutenticado usuario, SesionMesa sesion, String nombre, Instant ahora) {
        if (comensales.countByIdSesionAndRetiradoEnIsNull(sesion.getId()) >= MesaService.MAXIMO_COMENSALES) {
            throw ConflictoException.mesaLlenaParaElMesero(MesaService.MAXIMO_COMENSALES);
        }
        short orden = (short) (comensales.ultimoOrden(sesion.getId()).intValue() + 1);
        return comensales.saveAndFlush(
                Comensal.agregadaPorMesero(sesion.getIdNegocio(), sesion.getId(), nombre, orden, usuario.id(), ahora));
    }

    // ---------------------------------------------------------------------------------------------
    // Pedir por otros

    /** El menú para "Pedir para…": el mismo que ve la mesa, agotados incluidos (se muestran sin poder elegirse). */
    @Transactional(readOnly = true)
    public MenuComensalResponse menu(UsuarioAutenticado usuario) {
        return pedidosComensal.menu(usuario.idNegocio());
    }

    /**
     * Pide por una persona confirmada de la mesa, con las mismas reglas que cuando pide ella: la mesa
     * abierta (con la cuenta pedida, no), su parte sin pagar, productos del menú y disponibles, y los
     * mismos topes. El pedido va completo, sin pasar por su carrito.
     *
     * <p>Si su parte ya tiene un pago, lo nuevo va a una parte aparte, "Ana (2)", que se cobra aparte: así
     * quien ya pagó puede pedir más. Hay que pedirlo con {@code nuevaParte} (el mesero vio el aviso); sin
     * él, 409. Si ya hay una parte aparte suya sin pagar, el pedido suma a esa, en vez de abrir otra. Con la
     * parte sin pagos, {@code nuevaParte} no cambia nada: el pedido es de la persona.
     */
    @Transactional
    public MesaPersonalResponse pedir(
            UsuarioAutenticado usuario, Long idSesion, Long idComensal, List<ItemCarritoRequest> pedido, boolean nuevaParte) {
        SesionMesa sesion = mesasPersonal.sesionBloqueada(usuario, idSesion);
        Comensal comensal = comensales.findById(idComensal)
                .filter(c -> c.getIdSesion().equals(sesion.getId()) && !c.retirado())
                .orElseThrow(() -> new RecursoNoEncontradoException("Esa persona no está en esta mesa."));
        if (sesion.getEstado() != EstadoSesion.ABIERTA) {
            throw ConflictoException.cuentaPedidaEnLaMesa();
        }
        if (!comensal.confirmado()) {
            throw ConflictoException.sinConfirmarParaPedir(comensal.getNombre());
        }
        List<Linea> lineas = juntar(pedido);
        Map<Long, Producto> productosPorId = productosDelPedido(usuario, lineas);

        Instant ahora = reloj.instant();
        Comensal para = comensal;
        if (pagosComensal.existsByIdIdComensal(comensal.getId())) {
            if (!nuevaParte) {
                throw ConflictoException.partePagadaDe(comensal.getNombre());
            }
            para = parteAparte(usuario, sesion, comensal, ahora);
        }

        Pedido nuevo = pedidos.save(Pedido.delMesero(sesion.getIdNegocio(), sesion.getId(), para.getId(), usuario.id(), ahora));
        for (Linea linea : lineas) {
            Producto producto = productosPorId.get(linea.idProducto());
            ItemPedido item = new ItemPedido(
                    sesion.getIdNegocio(), sesion.getId(), para.getId(), producto, (short) linea.cantidad(), linea.nota(), ahora);
            item.enviar(nuevo.getId(), producto);
            items.save(item);
        }
        sesion.registrarActividad(ahora);
        avisos.publishEvent(new AvisoTiempoReal.CambioEnMesa(sesion.getIdNegocio(), sesion.getId()));
        avisos.publishEvent(new AvisoTiempoReal.CambioEnCocina(sesion.getIdNegocio(), sesion.getId()));
        avisos.publishEvent(new AvisoPush(sesion.getIdNegocio(), sesion.getId(), AvisoPush.Tipo.PEDIDO_NUEVO));
        return mesasPersonal.mesa(usuario, sesion.getId());
    }

    /**
     * La parte aparte de quien ya tiene un pago: la suya que sigue sin pagar, si la hay ("Ana (2)"); si no,
     * una nueva con el siguiente número. Los nombres que cuentan son los que ve el mesero (quienes están en
     * la mesa y las partes de la cuenta), para que el aviso de la web diga el mismo nombre.
     */
    private Comensal parteAparte(UsuarioAutenticado usuario, SesionMesa sesion, Comensal comensal, Instant ahora) {
        for (Comensal otra : comensales.findByIdSesionOrderByOrdenAsc(sesion.getId())) {
            if (!otra.retirado() && otra.sinCelular() && esParteDe(otra.getNombre(), comensal.getNombre())
                    && !pagosComensal.existsByIdIdComensal(otra.getId())) {
                return otra;
            }
        }
        MesaPersonalResponse comoLaVe = mesasPersonal.mesa(usuario, sesion.getId());
        Set<String> nombres = new HashSet<>();
        comoLaVe.comensales().forEach(c -> nombres.add(c.nombre()));
        comoLaVe.cuenta().partes().forEach(p -> nombres.add(p.nombre()));
        return agregarPersona(usuario, sesion, nombreDeNuevaParte(comensal.getNombre(), nombres), ahora);
    }

    private record Linea(Long idProducto, int cantidad, String nota) {
    }

    /** Junta las líneas del mismo producto con la misma nota, como el carrito. Aplica los mismos topes. */
    private static List<Linea> juntar(List<ItemCarritoRequest> pedido) {
        Map<List<Object>, Linea> juntas = new LinkedHashMap<>();
        for (ItemCarritoRequest item : pedido) {
            String nota = PedidosComensalService.limpiarNota(item.nota());
            juntas.merge(Arrays.asList(item.idProducto(), nota), new Linea(item.idProducto(), item.cantidad(), nota),
                    (a, b) -> new Linea(a.idProducto(), a.cantidad() + b.cantidad(), a.nota()));
        }
        if (juntas.size() > PedidosComensalService.MAXIMO_LINEAS_CARRITO) {
            throw new DatoInvalidoException("items",
                    "Un pedido puede tener hasta " + PedidosComensalService.MAXIMO_LINEAS_CARRITO + " productos distintos.");
        }
        for (Linea linea : juntas.values()) {
            if (linea.cantidad() > PedidosComensalService.MAXIMO_CANTIDAD) {
                throw new DatoInvalidoException("cantidad",
                        "Puedes pedir hasta " + PedidosComensalService.MAXIMO_CANTIDAD + " de un mismo producto.");
            }
        }
        return List.copyOf(juntas.values());
    }

    /** Los productos del pedido, todos del menú de este negocio y disponibles. */
    private Map<Long, Producto> productosDelPedido(UsuarioAutenticado usuario, Collection<Linea> lineas) {
        Set<Long> ids = lineas.stream().map(Linea::idProducto).collect(Collectors.toSet());
        Map<Long, Producto> porId = productos.findAllById(ids).stream()
                .filter(p -> Objects.equals(p.getIdNegocio(), usuario.idNegocio()))
                .collect(Collectors.toMap(Producto::getId, Function.identity()));
        if (porId.size() != ids.size()) {
            throw new RecursoNoEncontradoException("Ese producto no está en el menú.");
        }
        List<String> agotados = lineas.stream()
                .map(l -> porId.get(l.idProducto()))
                .filter(p -> !p.isDisponible())
                .map(Producto::getNombre)
                .distinct()
                .toList();
        if (!agotados.isEmpty()) {
            throw ConflictoException.agotados(agotados);
        }
        return porId;
    }

    /**
     * El nombre de la parte aparte: "Ana" pasa a "Ana (2)"; si ya existe, "Ana (3)". De "Ana (2)" también
     * sale "Ana (3)". Cabe en {@link Comensal#LONGITUD_MAXIMA_NOMBRE}.
     */
    static String nombreDeNuevaParte(String nombre, Collection<String> enLaMesa) {
        for (int numero = 2; ; numero++) {
            String candidata = conNumero(nombre, numero);
            if (!enLaMesa.contains(candidata)) {
                return candidata;
            }
        }
    }

    /** ¿"Ana (2)" es una parte aparte de "Ana" (o de "Ana (3)")? El mismo nombre de base, con número 2 o más. */
    static boolean esParteDe(String candidata, String nombre) {
        Matcher sufijo = SUFIJO_DE_PARTE.matcher(candidata);
        if (!sufijo.find() || sufijo.group(1).length() > 3) {
            return false;
        }
        int numero = Integer.parseInt(sufijo.group(1));
        return numero >= 2 && candidata.equals(conNumero(nombre, numero));
    }

    /** "Ana" con el número 2 → "Ana (2)"; el nombre se recorta si hace falta para caber. */
    private static String conNumero(String nombre, int numero) {
        String base = SUFIJO_DE_PARTE.matcher(nombre).replaceFirst("");
        String sufijo = " (" + numero + ")";
        String recortada = base.length() + sufijo.length() > Comensal.LONGITUD_MAXIMA_NOMBRE
                ? base.substring(0, Comensal.LONGITUD_MAXIMA_NOMBRE - sufijo.length()).strip()
                : base;
        return recortada + sufijo;
    }
}
