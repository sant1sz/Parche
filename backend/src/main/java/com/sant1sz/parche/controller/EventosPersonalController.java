package com.sant1sz.parche.controller;

import com.sant1sz.parche.config.AutenticacionPersonal;
import com.sant1sz.parche.service.TiempoRealService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Tiempo real del personal: avisos de las mesas de su negocio. La cocina tendrá los suyos en el
 * bloque 7; por ahora este canal es de meseros y dueños.
 */
@RestController
@RequestMapping("/api/personal")
@PreAuthorize("hasAnyRole('MESERO', 'DUENO')")
public class EventosPersonalController {

    private final TiempoRealService tiempoReal;

    public EventosPersonalController(TiempoRealService tiempoReal) {
        this.tiempoReal = tiempoReal;
    }

    @GetMapping(path = "/eventos", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> eventos(AutenticacionPersonal sesion) {
        return RespuestasSse.de(tiempoReal.conectarPersonal(sesion.getPrincipal(), sesion.getCredentials()));
    }
}
