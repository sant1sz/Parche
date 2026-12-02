package com.sant1sz.parche.controller;

import com.sant1sz.parche.config.ComensalActual;
import com.sant1sz.parche.dto.SesionComensalResponse;
import com.sant1sz.parche.service.CookiesComensal;
import com.sant1sz.parche.service.MesaService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** La mesa del comensal que tiene la cookie {@code parche_comensal}. */
@RestController
@RequestMapping("/api/comensal")
public class ComensalController {

    private final MesaService mesaService;
    private final CookiesComensal cookies;

    public ComensalController(MesaService mesaService, CookiesComensal cookies) {
        this.mesaService = mesaService;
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
}
