package com.sant1sz.parche.service;

import com.sant1sz.parche.config.ComensalActual;
import com.sant1sz.parche.dto.CuentaMesaResponse;
import com.sant1sz.parche.dto.MenuComensalResponse;
import com.sant1sz.parche.dto.MesaComensalResponse;
import com.sant1sz.parche.exception.ComensalSinSesionException;
import com.sant1sz.parche.exception.ConflictoException;
import com.sant1sz.parche.exception.DatoInvalidoException;
import com.sant1sz.parche.exception.ProductosNoDisponiblesException;
import com.sant1sz.parche.exception.RecursoNoEncontradoException;
import com.sant1sz.parche.model.Categoria;
import com.sant1sz.parche.model.Comensal;
import com.sant1sz.parche.model.EstadoPago;
import com.sant1sz.parche.model.EstadoPedido;
import com.sant1sz.parche.model.EstadoSesion;
import com.sant1sz.parche.model.ItemPedido;
import com.sant1sz.parche.model.Pedido;
import com.sant1sz.parche.model.Producto;
import com.sant1sz.parche.model.SesionMesa;
import com.sant1sz.parche.model.Usuario;
import com.sant1sz.parche.repository.CategoriaRepository;
import com.sant1sz.parche.repository.ComensalRepository;
import com.sant1sz.parche.repository.ItemPedidoRepository;
import com.sant1sz.parche.repository.MesaRepository;
import com.sant1sz.parche.repository.PagoComensalRepository;
import com.sant1sz.parche.repository.PagoRepository;
import com.sant1sz.parche.repository.PedidoRepository;
import com.sant1sz.parche.repository.ProductoRepository;
import com.sant1sz.parche.repository.SesionMesaRepository;
import com.sant1sz.parche.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El menú, el carrito y los pedidos de un comensal. Cada uno edita solo su carrito; la mesa ve lo
 * de todos.
 *
 * <p>Retención: el pedido de un comensal sin confirmar se guarda igual, pero la cocina no lo ve
 * hasta que el mesero lo confirme ({@link #visibleParaLaCocina}).
 */
@Service
public class PedidosComensalService {

    /** Líneas distintas que puede tener el carrito de una persona. */
    public static final int MAXIMO_LINEAS_CARRITO = 30;
    public static final int MAXIMO_CANTIDAD = ItemPedido.CANTIDAD_MAXIMA;
    public static final int LONGITUD_MAXIMA_NOTA = 140;

    private final CategoriaRepository categorias;
    private final ProductoRepository productos;
    private final SesionMesaRepository sesiones;
    private final ComensalRepository comensales;
    private final ItemPedidoRepository items;
    private final PedidoRepository pedidos;
    private final MesaRepository mesas;
    private final PagoComensalRepository pagosComensal;
    private final PagoRepository pagos;
    private final LlamadoService llamados;
    private final UsuarioRepository usuarios;
    private final ApplicationEventPublisher avisos;
    private final Clock reloj;

    public PedidosComensalService(
            CategoriaRepository categorias,
            ProductoRepository productos,
            SesionMesaRepository sesiones,
            ComensalRepository comensales,
            ItemPedidoRepository items,
            PedidoRepository pedidos,
            MesaRepository mesas,
            PagoComensalRepository pagosComensal,
            PagoRepository pagos,
            LlamadoService llamados,
            UsuarioRepository usuarios,
            ApplicationEventPublisher avisos,
            Clock reloj) {
        this.categorias = categorias;
        this.productos = productos;
        this.sesiones = sesiones;
        this.comensales = comensales;
        this.items = items;
        this.pedidos = pedidos;
        this.mesas = mesas;
        this.pagosComensal = pagosComensal;
        this.pagos = pagos;
        this.llamados = llamados;
        this.usuarios = usuarios;
        this.avisos = avisos;
        this.reloj = reloj;
    }

    /**
     * La cocina solo ve un pedido si no está cancelado y su comensal ya fue confirmado por el mesero.
     * Si después lo retiran, sus pedidos siguen: lo que se cocinó, se cobra (MesasPersonalService.retirar).
     */
    public static boolean visibleParaLaCocina(Pedido pedido, Comensal comensal) {
        return pedido.getEstado() != EstadoPedido.CANCELADO && comensal.confirmado();
    }

    // ---------------------------------------------------------------------------------------------
    // Lectura

    /** Categorías activas con todos sus productos, agotados incluidos. Las categorías vacías no aparecen. */
    @Transactional(readOnly = true)
    public MenuComensalResponse menu(ComensalActual actual) {
        return menu(actual.idNegocio());
    }

    /** El mismo menú, para el mesero que pide por alguien (MeseroService). */
    @Transactional(readOnly = true)
    public MenuComensalResponse menu(Long idNegocio) {
        Map<Long, List<MenuComensalResponse.Producto>> porCategoria = productos
                .findByIdNegocioOrderByOrdenAscIdAsc(idNegocio).stream()
                .collect(Collectors.groupingBy(
                        Producto::getIdCategoria,
                        Collectors.mapping(
                                p -> new MenuComensalResponse.Producto(
                                        p.getId(), p.getNombre(), p.getDescripcion(), p.getPrecio(), p.isDisponible()),
                                Collectors.toList())));
        List<MenuComensalResponse.Categoria> resultado = categorias
                .findByIdNegocioAndActivaTrueOrderByOrdenAscIdAsc(idNegocio).stream()
                .filter(c -> porCategoria.containsKey(c.getId()))
                .map((Categoria c) -> new MenuComensalResponse.Categoria(c.getId(), c.getNombre(), porCategoria.get(c.getId())))
                .toList();
        return new MenuComensalResponse(resultado);
    }

    @Transactional(readOnly = true)
    public MesaComensalResponse mesa(ComensalActual actual) {
        return vista(actual);
    }

    // ---------------------------------------------------------------------------------------------
    // Carrito

    /** Agrega al carrito propio. Si ya hay una línea del mismo producto con la misma nota, suma la cantidad. */
    @Transactional
    public MesaComensalResponse agregar(ComensalActual actual, Long idProducto, int cantidad, String nota) {
        // Como en pedir: con la fila de la mesa bloqueada, la sesión y el carrito que se leen son los
        // de ahora, y este cambio no pisa un cierre de mesa ni un "Pedir" que ocurran al mismo tiempo.
        mesas.bloquear(actual.idMesa());
        SesionMesa sesion = sesionParaPedir(actual);
        Producto producto = productoDisponible(actual, idProducto);
        String notaLimpia = limpiarNota(nota);
        Instant ahora = reloj.instant();

        List<ItemPedido> carrito = items.findByIdComensalAndIdPedidoIsNullOrderByIdAsc(actual.idComensal());
        ItemPedido igual = carrito.stream()
                .filter(i -> i.getIdProducto().equals(idProducto) && Objects.equals(i.getNota(), notaLimpia))
                .findFirst()
                .orElse(null);
        if (igual != null) {
            int total = igual.getCantidad() + cantidad;
            if (total > MAXIMO_CANTIDAD) {
                throw new DatoInvalidoException("cantidad", "Puedes pedir hasta " + MAXIMO_CANTIDAD + " de un mismo producto.");
            }
            igual.cambiarCantidad((short) total);
        } else {
            if (carrito.size() >= MAXIMO_LINEAS_CARRITO) {
                throw ConflictoException.carritoLleno(MAXIMO_LINEAS_CARRITO);
            }
            items.save(new ItemPedido(
                    actual.idNegocio(), actual.idSesion(), actual.idComensal(), producto, (short) cantidad, notaLimpia, ahora));
        }
        registrarActividad(actual, sesion, ahora);
        avisarCambio(actual);
        return vista(actual);
    }

    /**
     * Cambia la cantidad y la nota de una línea del carrito propio. Si con la nota nueva queda igual a
     * otra línea (mismo producto, misma nota), se juntan en una, como al agregar.
     */
    @Transactional
    public MesaComensalResponse cambiar(ComensalActual actual, Long idItem, int cantidad, String nota) {
        mesas.bloquear(actual.idMesa());
        SesionMesa sesion = sesionParaPedir(actual);
        ItemPedido item = itemDelCarrito(actual, idItem);
        String notaLimpia = limpiarNota(nota);
        ItemPedido igual = items.findByIdComensalAndIdPedidoIsNullOrderByIdAsc(actual.idComensal()).stream()
                .filter(i -> !i.getId().equals(item.getId())
                        && i.getIdProducto().equals(item.getIdProducto())
                        && Objects.equals(i.getNota(), notaLimpia))
                .findFirst()
                .orElse(null);
        if (igual != null) {
            int total = igual.getCantidad() + cantidad;
            if (total > MAXIMO_CANTIDAD) {
                throw new DatoInvalidoException("cantidad", "Puedes pedir hasta " + MAXIMO_CANTIDAD + " de un mismo producto.");
            }
            igual.cambiarCantidad((short) total);
            items.delete(item);
        } else {
            item.cambiarCantidad((short) cantidad);
            item.cambiarNota(notaLimpia);
        }
        registrarActividad(actual, sesion, reloj.instant());
        avisarCambio(actual);
        return vista(actual);
    }

    @Transactional
    public MesaComensalResponse quitar(ComensalActual actual, Long idItem) {
        mesas.bloquear(actual.idMesa());
        SesionMesa sesion = sesionActiva(actual);
        items.delete(itemDelCarrito(actual, idItem));
        registrarActividad(actual, sesion, reloj.instant());
        avisarCambio(actual);
        return vista(actual);
    }

    // ---------------------------------------------------------------------------------------------
    // Pedir

    /**
     * Envía todo el carrito propio como un pedido. Toma el bloqueo de la fila de la mesa: dos toques
     * seguidos en "Pedir" no crean dos pedidos (el segundo encuentra el carrito vacío).
     */
    @Transactional
    public MesaComensalResponse pedir(ComensalActual actual) {
        mesas.bloquear(actual.idMesa());
        // Se lee después de bloquear: el estado de la sesión y el carrito son los de ahora.
        SesionMesa sesion = sesionParaPedir(actual);

        List<ItemPedido> carrito = items.findByIdComensalAndIdPedidoIsNullOrderByIdAsc(actual.idComensal());
        if (carrito.isEmpty()) {
            throw ConflictoException.carritoVacio();
        }
        Map<Long, Producto> productosPorId = productos
                .findAllById(carrito.stream().map(ItemPedido::getIdProducto).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Producto::getId, Function.identity()));
        List<Long> noDisponibles = carrito.stream()
                .filter(i -> !disponible(productosPorId.get(i.getIdProducto()), actual.idNegocio()))
                .map(ItemPedido::getId)
                .toList();
        if (!noDisponibles.isEmpty()) {
            throw new ProductosNoDisponiblesException(noDisponibles);
        }

        Instant ahora = reloj.instant();
        Pedido pedido = pedidos.save(new Pedido(actual.idNegocio(), actual.idSesion(), actual.idComensal(), ahora));
        carrito.forEach(i -> i.enviar(pedido.getId(), productosPorId.get(i.getIdProducto())));
        registrarActividad(actual, sesion, ahora);
        // La cocina lo ve ya si el comensal está confirmado; si no, cuando el mesero lo confirme.
        if (comensales.findById(actual.idComensal()).map(Comensal::confirmado).orElse(false)) {
            avisos.publishEvent(new AvisoTiempoReal.CambioEnCocina(actual.idNegocio(), actual.idSesion()));
            avisos.publishEvent(new AvisoPush(actual.idNegocio(), actual.idSesion(), AvisoPush.Tipo.PEDIDO_NUEVO));
        }
        avisarCambio(actual);
        return vista(actual);
    }

    // ---------------------------------------------------------------------------------------------

    /** La mesa y el personal de su negocio se enteran después del commit (TiempoRealService). */
    private void avisarCambio(ComensalActual actual) {
        avisos.publishEvent(new AvisoTiempoReal.CambioEnMesa(actual.idNegocio(), actual.idSesion()));
    }

    private MesaComensalResponse vista(ComensalActual actual) {
        items.flush();
        SesionMesa sesion = sesiones.findById(actual.idSesion()).orElseThrow(ComensalSinSesionException::mesaCerrada);
        List<ItemPedido> todos = items.findByIdSesionOrderByIdAsc(sesion.getId());
        Map<Long, Producto> productosPorId = productos
                .findAllById(todos.stream().map(ItemPedido::getIdProducto).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Producto::getId, Function.identity()));
        Map<Long, List<ItemPedido>> itemsPorPedido = todos.stream()
                .filter(i -> !i.enCarrito())
                .collect(Collectors.groupingBy(ItemPedido::getIdPedido));
        List<Pedido> deLaSesion = pedidos.findByIdSesionOrderByCreadoEnAscIdAsc(sesion.getId());
        Map<Long, List<Pedido>> pedidosPorComensal = deLaSesion.stream().collect(Collectors.groupingBy(Pedido::getIdComensal));
        // "Lo pidió Andrés": los meseros que pidieron por alguien de la mesa. Solo el primer nombre: la mesa
        // no necesita el nombre completo de quien la atiende.
        Set<Long> idsMeseros = deLaSesion.stream().map(Pedido::getPedidoPor).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> meseros = idsMeseros.isEmpty() ? Map.of() : usuarios.findAllById(idsMeseros).stream()
                .collect(Collectors.toMap(Usuario::getId, u -> primerNombre(u.getNombre())));
        // Quien ya no está en la mesa sigue apareciendo si pidió algo que no se canceló: se cocina y se cobra.
        List<Comensal> enLaMesa = comensales.findByIdSesionOrderByOrdenAsc(sesion.getId()).stream()
                .filter(c -> !c.retirado() || pedidosPorComensal.getOrDefault(c.getId(), List.of()).stream()
                        .anyMatch(p -> p.getEstado() != EstadoPedido.CANCELADO))
                .toList();

        List<MesaComensalResponse.Persona> personas = enLaMesa.stream().map(c -> {
            List<MesaComensalResponse.Item> carrito = c.retirado() ? List.of() : todos.stream()
                    .filter(i -> i.enCarrito() && i.getIdComensal().equals(c.getId()))
                    .map(i -> itemDeCarrito(i, productosPorId.get(i.getIdProducto()), actual.idNegocio()))
                    .toList();
            List<MesaComensalResponse.PedidoEnviado> enviados = pedidosPorComensal.getOrDefault(c.getId(), List.of()).stream()
                    .map(p -> {
                        List<MesaComensalResponse.Item> lineas = itemsPorPedido.getOrDefault(p.getId(), List.of()).stream()
                                .map(PedidosComensalService::itemEnviado)
                                .toList();
                        return new MesaComensalResponse.PedidoEnviado(
                                p.getId(), p.getEstado(), !visibleParaLaCocina(p, c) && p.getEstado() != EstadoPedido.CANCELADO,
                                p.getCreadoEn(), lineas, suma(lineas),
                                p.getPedidoPor() == null ? null : meseros.getOrDefault(p.getPedidoPor(), "el mesero"));
                    })
                    .toList();
            long totalPedido = enviados.stream()
                    .filter(p -> p.estado() != EstadoPedido.CANCELADO)
                    .mapToLong(MesaComensalResponse.PedidoEnviado::total)
                    .sum();
            return new MesaComensalResponse.Persona(
                    c.getId(), c.getNombre(), c.getOrden(), c.confirmado(), c.retirado(), c.sinCelular(), carrito, enviados, suma(carrito),
                    totalPedido);
        }).toList();

        Comensal yo = enLaMesa.stream()
                .filter(c -> c.getId().equals(actual.idComensal()) && !c.retirado())
                .findFirst()
                .orElseThrow(ComensalSinSesionException::yaNoEstas);
        LlamadoService.ParaElComensal campana = llamados.paraElComensal(yo.getId());
        return new MesaComensalResponse(
                sesion.getId(),
                sesion.getEstado(),
                yo.getId(),
                yo.confirmado(),
                personas,
                personas.stream().mapToLong(MesaComensalResponse.Persona::totalPedido).sum(),
                miParte(yo.getId()),
                campana.miLlamado(),
                campana.segundosParaLlamar());
    }

    /** Para el pie del menú: con la parte cubierta, no se ofrece "Pagar mi parte". */
    private CuentaMesaResponse.EstadoParte miParte(Long idComensal) {
        return pagosComensal.findByIdIdComensal(idComensal)
                .flatMap(cubierto -> pagos.findById(cubierto.getIdPago()))
                .map(pago -> pago.getEstado() == EstadoPago.CONFIRMADO
                        ? CuentaMesaResponse.EstadoParte.PAGADO
                        : CuentaMesaResponse.EstadoParte.POR_CONFIRMAR)
                .orElse(CuentaMesaResponse.EstadoParte.SIN_PAGAR);
    }

    /** En el carrito se muestran el nombre y el precio vigentes del producto: así un cambio del menú se ve antes de pedir. */
    private static MesaComensalResponse.Item itemDeCarrito(ItemPedido item, Producto producto, Long idNegocio) {
        long precio = producto == null ? item.getPrecioUnitario() : producto.getPrecio();
        String nombre = producto == null ? item.getNombreProducto() : producto.getNombre();
        return new MesaComensalResponse.Item(
                item.getId(), item.getIdProducto(), nombre, precio, item.getCantidad(), item.getNota(),
                precio * item.getCantidad(), disponible(producto, idNegocio));
    }

    private static MesaComensalResponse.Item itemEnviado(ItemPedido item) {
        return new MesaComensalResponse.Item(
                item.getId(), item.getIdProducto(), item.getNombreProducto(), item.getPrecioUnitario(), item.getCantidad(),
                item.getNota(), item.subtotal(), true);
    }

    private static long suma(List<MesaComensalResponse.Item> lineas) {
        return lineas.stream().mapToLong(MesaComensalResponse.Item::subtotal).sum();
    }

    private static boolean disponible(Producto producto, Long idNegocio) {
        return producto != null && producto.getIdNegocio().equals(idNegocio) && producto.isDisponible();
    }

    private Producto productoDisponible(ComensalActual actual, Long idProducto) {
        Producto producto = productos.findByIdAndIdNegocio(idProducto, actual.idNegocio())
                .orElseThrow(() -> new RecursoNoEncontradoException("Ese producto no está en el menú."));
        if (!producto.isDisponible()) {
            throw ConflictoException.productoNoDisponible();
        }
        return producto;
    }

    private ItemPedido itemDelCarrito(ComensalActual actual, Long idItem) {
        return items.findByIdAndIdComensal(idItem, actual.idComensal())
                .filter(ItemPedido::enCarrito)
                .orElseThrow(() -> new RecursoNoEncontradoException("Ese producto no está en tu carrito."));
    }

    private SesionMesa sesionActiva(ComensalActual actual) {
        return sesiones.findById(actual.idSesion())
                .filter(SesionMesa::activa)
                .orElseThrow(ComensalSinSesionException::mesaCerrada);
    }

    /** Solo se agrega o se pide con la sesión abierta: con la cuenta pedida, no. */
    private SesionMesa sesionParaPedir(ComensalActual actual) {
        SesionMesa sesion = sesionActiva(actual);
        if (sesion.getEstado() != EstadoSesion.ABIERTA) {
            throw ConflictoException.cuentaPedida();
        }
        // Su parte ya está cubierta por un pago: lo nuevo no se podría cobrar (un pago por persona).
        if (pagosComensal.existsByIdIdComensal(actual.idComensal())) {
            throw ConflictoException.partePagada();
        }
        return sesion;
    }

    /**
     * Un cambio en el carrito o un pedido mantiene viva la sesión, pero solo si quien lo hace está
     * confirmado: con una foto del QR no se mantiene abierta una mesa, y un grupo nuevo sin confirmar
     * no borra la marca "revisar" de una mesa con pendientes de antes.
     */
    private void registrarActividad(ComensalActual actual, SesionMesa sesion, Instant ahora) {
        if (comensales.findById(actual.idComensal()).map(Comensal::confirmado).orElse(false)) {
            sesion.registrarActividad(ahora);
        }
    }

    /** Sin espacios de sobra; vacía es sin nota. Hasta 140 caracteres ya limpia. */
    static String limpiarNota(String nota) {
        if (nota == null) {
            return null;
        }
        String limpia = nota.strip().replaceAll("\\s+", " ");
        if (limpia.isEmpty()) {
            return null;
        }
        if (limpia.length() > LONGITUD_MAXIMA_NOTA) {
            throw new DatoInvalidoException("nota", "La nota puede tener hasta " + LONGITUD_MAXIMA_NOTA + " caracteres.");
        }
        return limpia;
    }

    /** "Andrés Felipe Gómez" → "Andrés". */
    static String primerNombre(String nombre) {
        return nombre.strip().split("\\s+")[0];
    }
}
