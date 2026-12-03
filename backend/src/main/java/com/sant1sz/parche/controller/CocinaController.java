package com.sant1sz.parche.controller;

import com.sant1sz.parche.config.AutenticacionPersonal;
import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.CocinaResponse;
import com.sant1sz.parche.service.CocinaService;
import com.sant1sz.parche.service.TiempoRealService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * La pantalla de la cocina (rol cocina o dueño). Cada cambio de estado responde con la pantalla
 * actualizada. Un pedido que ya no está en el estado esperado responde 409 (ESTADO_DESACTUALIZADO).
 */
@RestController
@RequestMapping("/api/cocina")
@PreAuthorize("hasAnyRole('COCINA', 'DUENO')")
public class CocinaController {

    private final CocinaService cocina;
    private final TiempoRealService tiempoReal;

    public CocinaController(CocinaService cocina, TiempoRealService tiempoReal) {
        this.cocina = cocina;
        this.tiempoReal = tiempoReal;
    }

    @GetMapping("/pedidos")
    public CocinaResponse pedidos(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return cocina.listar(usuario);
    }

    /** "Empezar": Nuevo → Preparando. */
    @PostMapping("/pedidos/{id}/empezar")
    public CocinaResponse empezar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id) {
        cocina.empezar(usuario, id);
        return cocina.listar(usuario);
    }

    /** "Listo" desde Preparando, o "Ya está listo" desde Nuevo. */
    @PostMapping("/pedidos/{id}/listo")
    public CocinaResponse listo(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id) {
        cocina.listo(usuario, id);
        return cocina.listar(usuario);
    }

    /** "Entregado" desde "Listos para llevar", cuando la cocina entrega directo. */
    @PostMapping("/pedidos/{id}/entregado")
    public CocinaResponse entregado(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id) {
        cocina.entregar(usuario, id);
        return cocina.listar(usuario);
    }

    /** "Entendido" en un pedido cancelado: sale de la pantalla. */
    @PostMapping("/pedidos/{id}/cancelacion-vista")
    public CocinaResponse cancelacionVista(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id) {
        cocina.cancelacionVista(usuario, id);
        return cocina.listar(usuario);
    }

    /** Tiempo real de la cocina: evento "pedidos" cuando cambia lo que ve (TiempoRealService). */
    @GetMapping(path = "/eventos", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> eventos(AutenticacionPersonal sesion) {
        return RespuestasSse.de(tiempoReal.conectarCocina(sesion.getPrincipal(), sesion.getCredentials()));
    }
}
