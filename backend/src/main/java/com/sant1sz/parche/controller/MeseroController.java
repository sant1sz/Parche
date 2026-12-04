package com.sant1sz.parche.controller;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.AgregarComensalRequest;
import com.sant1sz.parche.dto.MenuComensalResponse;
import com.sant1sz.parche.dto.MesaDelLocalResponse;
import com.sant1sz.parche.dto.MesaPersonalResponse;
import com.sant1sz.parche.dto.PedidoMeseroRequest;
import com.sant1sz.parche.service.MeseroService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** El modo mesero: abrir una mesa sin escaneo, agregar a alguien sin celular y pedir por otros. */
@RestController
@RequestMapping("/api/personal")
@PreAuthorize("hasAnyRole('MESERO', 'DUENO')")
public class MeseroController {

    private final MeseroService mesero;

    public MeseroController(MeseroService mesero) {
        this.mesero = mesero;
    }

    /** Las mesas del negocio, por número, con si están libres: para "Abrir mesa". */
    @GetMapping("/mesas/todas")
    public List<MesaDelLocalResponse> mesasDelLocal(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return mesero.mesasDelLocal(usuario);
    }

    /** Abre una mesa sin que nadie escanee. Si ya está abierta, 409 (MESA_OCUPADA). */
    @PostMapping("/mesas/{idMesa}/abrir")
    public MesaPersonalResponse abrir(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long idMesa) {
        return mesero.abrir(usuario, idMesa);
    }

    /** Agrega a la mesa a alguien sin celular, ya confirmado. */
    @PostMapping("/sesiones/{idSesion}/comensales")
    public MesaPersonalResponse agregar(
            @AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long idSesion,
            @Valid @RequestBody AgregarComensalRequest solicitud) {
        return mesero.agregar(usuario, idSesion, solicitud.nombre());
    }

    /** El menú para "Pedir para…", agotados incluidos. */
    @GetMapping("/menu")
    public MenuComensalResponse menu(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return mesero.menu(usuario);
    }

    /**
     * Pide por una persona confirmada de la mesa; va a la cocina como cualquier pedido. Con su parte
     * paga responde 409 (PARTE_PAGADA); con {@code "nuevaParte": true} lo pide a nombre de "Ana (2)".
     */
    @PostMapping("/sesiones/{idSesion}/comensales/{idComensal}/pedidos")
    public MesaPersonalResponse pedir(
            @AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long idSesion,
            @PathVariable Long idComensal,
            @Valid @RequestBody PedidoMeseroRequest solicitud) {
        return mesero.pedir(usuario, idSesion, idComensal, solicitud.items(), Boolean.TRUE.equals(solicitud.nuevaParte()));
    }
}
