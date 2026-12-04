package com.sant1sz.parche.controller;

import com.sant1sz.parche.config.ComensalActual;
import com.sant1sz.parche.dto.CambiarItemRequest;
import com.sant1sz.parche.dto.CuentaComensalResponse;
import com.sant1sz.parche.dto.ItemCarritoRequest;
import com.sant1sz.parche.dto.LlamadoRequest;
import com.sant1sz.parche.dto.MenuComensalResponse;
import com.sant1sz.parche.dto.MesaComensalResponse;
import com.sant1sz.parche.dto.PagoRequest;
import com.sant1sz.parche.dto.SesionComensalResponse;
import com.sant1sz.parche.dto.WifiResponse;
import com.sant1sz.parche.model.QrPago;
import com.sant1sz.parche.service.CookiesComensal;
import com.sant1sz.parche.service.CuentaService;
import com.sant1sz.parche.service.LlamadoService;
import com.sant1sz.parche.service.MesaService;
import com.sant1sz.parche.service.PedidosComensalService;
import com.sant1sz.parche.service.TiempoRealService;
import com.sant1sz.parche.service.WifiService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** La mesa del comensal que tiene la cookie {@code parche_comensal}: su lugar, el menú, su carrito y sus pedidos. */
@RestController
@RequestMapping("/api/comensal")
public class ComensalController {

    private final MesaService mesaService;
    private final PedidosComensalService pedidos;
    private final CookiesComensal cookies;
    private final TiempoRealService tiempoReal;
    private final CuentaService cuentas;
    private final LlamadoService llamados;
    private final WifiService wifi;

    public ComensalController(
            MesaService mesaService,
            PedidosComensalService pedidos,
            CookiesComensal cookies,
            TiempoRealService tiempoReal,
            CuentaService cuentas,
            LlamadoService llamados,
            WifiService wifi) {
        this.mesaService = mesaService;
        this.pedidos = pedidos;
        this.cookies = cookies;
        this.tiempoReal = tiempoReal;
        this.cuentas = cuentas;
        this.llamados = llamados;
        this.wifi = wifi;
    }

    /**
     * "Compartir el Wi-Fi": la red, la clave y el código QR del negocio de su mesa. Solo para quien el
     * mesero ya confirmó (409 SIN_CONFIRMAR si no); 404 si el negocio no tiene. Nunca en un caché.
     */
    @GetMapping("/wifi")
    public ResponseEntity<WifiResponse> wifi(ComensalActual comensal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(wifi.paraComensal(comensal));
    }

    /** Llama al mesero, con un motivo opcional. Con un llamado activo no crea otro. Responde la mesa. */
    @PostMapping("/llamados")
    public MesaComensalResponse llamar(ComensalActual comensal, @RequestBody(required = false) LlamadoRequest solicitud) {
        llamados.llamar(comensal, solicitud == null ? null : solicitud.motivo());
        return pedidos.mesa(comensal);
    }

    /** "Ya no lo necesito". */
    @PostMapping("/llamados/cancelar")
    public MesaComensalResponse cancelarLlamado(ComensalActual comensal) {
        llamados.cancelar(comensal);
        return pedidos.mesa(comensal);
    }

    /** "Recordar al mesero": vuelve a sonar, si nadie ha dicho "Voy" en los últimos minutos. */
    @PostMapping("/llamados/recordar")
    public MesaComensalResponse recordarLlamado(ComensalActual comensal) {
        llamados.recordar(comensal);
        return pedidos.mesa(comensal);
    }

    /** La cuenta de la mesa: la parte de cada persona, quién pagó qué y cómo pagar. */
    @GetMapping("/cuenta")
    public CuentaComensalResponse cuenta(ComensalActual comensal) {
        return cuentas.cuenta(comensal);
    }

    /** "Pedir la cuenta": la mesa deja de pedir y el mesero lo ve. */
    @PostMapping("/cuenta/pedir")
    public CuentaComensalResponse pedirCuenta(ComensalActual comensal) {
        cuentas.pedirCuenta(comensal);
        return cuentas.cuenta(comensal);
    }

    /** Paga unas partes (la suya, la de otros o ambas) y avisa al mesero, que confirma después. */
    @PostMapping("/pagos")
    public CuentaComensalResponse pagar(ComensalActual comensal, @Valid @RequestBody PagoRequest solicitud) {
        cuentas.pagar(comensal, solicitud);
        return cuentas.cuenta(comensal);
    }

    /** La imagen del QR de Bre-B del negocio de la mesa (y de ningún otro). */
    @GetMapping("/cuenta/qr")
    public ResponseEntity<byte[]> qr(ComensalActual comensal) {
        QrPago qr = cuentas.qr(comensal.idNegocio());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(qr.getTipoContenido()))
                .cacheControl(CacheControl.noCache().cachePrivate())
                .body(qr.getContenido());
    }

    /**
     * Tiempo real: avisos de su mesa (TiempoRealService). Sin lugar válido responde 401 como los demás;
     * si lo quitan o la mesa se cierra, la conexión termina con el evento "fin".
     */
    @GetMapping(path = "/eventos", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> eventos(ComensalActual comensal) {
        return RespuestasSse.de(tiempoReal.conectarComensal(comensal));
    }

    /** Su mesa, él mismo y quienes están con él. Sirve para recuperar el lugar al volver. */
    @GetMapping("/yo")
    public SesionComensalResponse yo(ComensalActual comensal) {
        return mesaService.vista(comensal);
    }

    /** Borra la cookie en este navegador ("No soy yo"). No saca a la persona de la mesa. */
    @PostMapping("/salir")
    public ResponseEntity<Void> salir() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.cookieVencida().toString())
                .build();
    }

    /** El menú de su negocio, con los productos agotados marcados. */
    @GetMapping("/menu")
    public MenuComensalResponse menu(ComensalActual comensal) {
        return pedidos.menu(comensal);
    }

    /** Lo que pide la mesa: el carrito y los pedidos de cada persona. */
    @GetMapping("/mesa")
    public MesaComensalResponse mesa(ComensalActual comensal) {
        return pedidos.mesa(comensal);
    }

    @PostMapping("/carrito")
    public MesaComensalResponse agregar(ComensalActual comensal, @Valid @RequestBody ItemCarritoRequest solicitud) {
        return pedidos.agregar(comensal, solicitud.idProducto(), solicitud.cantidad(), solicitud.nota());
    }

    @PatchMapping("/carrito/{idItem}")
    public MesaComensalResponse cambiar(
            ComensalActual comensal, @PathVariable Long idItem, @Valid @RequestBody CambiarItemRequest solicitud) {
        return pedidos.cambiar(comensal, idItem, solicitud.cantidad(), solicitud.nota());
    }

    @DeleteMapping("/carrito/{idItem}")
    public MesaComensalResponse quitar(ComensalActual comensal, @PathVariable Long idItem) {
        return pedidos.quitar(comensal, idItem);
    }

    /** "Pedir": envía todo el carrito propio a la cocina como un pedido. */
    @PostMapping("/pedidos")
    public MesaComensalResponse pedir(ComensalActual comensal) {
        return pedidos.pedir(comensal);
    }
}
