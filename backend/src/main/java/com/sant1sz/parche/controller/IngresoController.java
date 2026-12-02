package com.sant1sz.parche.controller;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.IngresoRequest;
import com.sant1sz.parche.dto.UsuarioResponse;
import com.sant1sz.parche.service.ServicioIngreso;
import com.sant1sz.parche.service.ServicioTokens;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Ingreso y salida del personal. La sesión viaja en una cookie httpOnly. */
@RestController
@RequestMapping("/api/auth")
public class IngresoController {

    private final ServicioIngreso ingreso;
    private final ServicioTokens tokens;

    public IngresoController(ServicioIngreso ingreso, ServicioTokens tokens) {
        this.ingreso = ingreso;
        this.tokens = tokens;
    }

    @PostMapping("/ingresar")
    public ResponseEntity<UsuarioResponse> ingresar(@Valid @RequestBody IngresoRequest solicitud, HttpServletRequest request) {
        // getRemoteAddr ya es la IP del cliente: Tomcat la toma de X-Forwarded-For si viene de un proxy interno.
        UsuarioAutenticado usuario = ingreso.ingresar(solicitud.correo(), solicitud.contrasena(), request.getRemoteAddr());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, tokens.cookie(tokens.emitir(usuario)).toString())
                .body(UsuarioResponse.de(usuario));
    }

    /** Borra la cookie. Funciona aunque la sesión ya haya vencido. */
    @PostMapping("/salir")
    public ResponseEntity<Void> salir() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, tokens.cookieVencida().toString())
                .build();
    }

    @GetMapping("/yo")
    public UsuarioResponse yo(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return UsuarioResponse.de(usuario);
    }
}
