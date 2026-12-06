package com.sant1sz.parche.controller;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.ClavePushResponse;
import com.sant1sz.parche.dto.EndpointPushRequest;
import com.sant1sz.parche.dto.SuscripcionPushRequest;
import com.sant1sz.parche.service.PushService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Notificaciones push en el dispositivo de cada persona del personal. Qué le llega a quién está en
 * {@link com.sant1sz.parche.service.AvisoPush}: el mesero recibe lo de las mesas, la cocina los pedidos
 * y el dueño ambos, siempre que las active en su dispositivo.
 */
@RestController
@RequestMapping("/api/personal/push")
@PreAuthorize("hasAnyRole('MESERO', 'DUENO', 'COCINA')")
public class PushController {

    private final PushService push;

    public PushController(PushService push) {
        this.push = push;
    }

    /** La clave pública VAPID para suscribirse; null si el push no está configurado en este servidor. */
    @GetMapping("/clave")
    public ClavePushResponse clave() {
        return push.clave();
    }

    /** Activa (o renueva) las notificaciones en este dispositivo. */
    @PutMapping
    public ResponseEntity<Void> guardar(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @Valid @RequestBody SuscripcionPushRequest solicitud) {
        push.guardar(usuario, solicitud);
        return ResponseEntity.noContent().build();
    }

    /** Las desactiva en este dispositivo (también al salir de la app). */
    @DeleteMapping
    public ResponseEntity<Void> borrar(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @Valid @RequestBody EndpointPushRequest solicitud) {
        push.borrar(usuario, solicitud.endpoint());
        return ResponseEntity.noContent().build();
    }

    /** "Probar": una notificación a este dispositivo. Responde enseguida (204); el envío sigue aparte. */
    @PostMapping("/prueba")
    public ResponseEntity<Void> probar(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @Valid @RequestBody EndpointPushRequest solicitud) {
        push.probar(usuario, solicitud.endpoint());
        return ResponseEntity.noContent().build();
    }
}
