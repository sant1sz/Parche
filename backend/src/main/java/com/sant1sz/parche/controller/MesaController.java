package com.sant1sz.parche.controller;

import com.sant1sz.parche.dto.MesaResponse;
import com.sant1sz.parche.dto.SesionComensalResponse;
import com.sant1sz.parche.dto.UnirseMesaRequest;
import com.sant1sz.parche.service.CookiesComensal;
import com.sant1sz.parche.service.MesaService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lo que hace el cliente al escanear el QR o la etiqueta NFC de una mesa. Público. */
@RestController
@RequestMapping("/api/mesas")
public class MesaController {

    private static final String PATRON_TOKEN = "^[A-Za-z0-9_-]{16,64}$";
    private static final String MENSAJE_TOKEN = "El código de la mesa no tiene un formato válido.";

    private final MesaService mesaService;
    private final CookiesComensal cookies;

    public MesaController(MesaService mesaService, CookiesComensal cookies) {
        this.mesaService = mesaService;
        this.cookies = cookies;
    }

    @GetMapping("/{token}")
    public MesaResponse porToken(@PathVariable @Pattern(regexp = PATRON_TOKEN, message = MENSAJE_TOKEN) String token) {
        return mesaService.obtenerPorToken(token);
    }

    /** Entra a la mesa con un nombre. Deja el token del comensal en una cookie httpOnly. */
    @PostMapping("/{token}/comensales")
    public ResponseEntity<SesionComensalResponse> unirse(
            @PathVariable @Pattern(regexp = PATRON_TOKEN, message = MENSAJE_TOKEN) String token,
            @Valid @RequestBody UnirseMesaRequest solicitud) {
        MesaService.Ingreso ingreso = mesaService.unirse(token, solicitud.nombre());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookies.cookie(ingreso.token()).toString())
                .body(ingreso.mesa());
    }
}
