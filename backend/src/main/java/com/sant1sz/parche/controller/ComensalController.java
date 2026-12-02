package com.sant1sz.parche.controller;

import com.sant1sz.parche.config.ComensalActual;
import com.sant1sz.parche.dto.CambiarItemRequest;
import com.sant1sz.parche.dto.ItemCarritoRequest;
import com.sant1sz.parche.dto.MenuComensalResponse;
import com.sant1sz.parche.dto.MesaComensalResponse;
import com.sant1sz.parche.dto.SesionComensalResponse;
import com.sant1sz.parche.service.CookiesComensal;
import com.sant1sz.parche.service.MesaService;
import com.sant1sz.parche.service.PedidosComensalService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** La mesa del comensal que tiene la cookie {@code parche_comensal}: su lugar, el menú, su carrito y sus pedidos. */
@RestController
@RequestMapping("/api/comensal")
public class ComensalController {

    private final MesaService mesaService;
    private final PedidosComensalService pedidos;
    private final CookiesComensal cookies;

    public ComensalController(MesaService mesaService, PedidosComensalService pedidos, CookiesComensal cookies) {
        this.mesaService = mesaService;
        this.pedidos = pedidos;
        this.cookies = cookies;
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
