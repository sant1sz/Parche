package com.sant1sz.parche.controller;

import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Controlador que solo existe en las pruebas (src/test): rutas con distintos permisos por rol. */
@RestController
@RequestMapping("/api/pruebas-seguridad")
class ControladorPruebasSeguridad {

    @GetMapping("/con-sesion")
    Map<String, String> conSesion() {
        return Map.of("acceso", "con sesión");
    }

    @GetMapping("/solo-dueno")
    @PreAuthorize("hasRole('DUENO')")
    Map<String, String> soloDueno() {
        return Map.of("acceso", "dueño");
    }

    @GetMapping("/cocina-o-mesero")
    @PreAuthorize("hasAnyRole('COCINA', 'MESERO')")
    Map<String, String> cocinaOMesero() {
        return Map.of("acceso", "cocina o mesero");
    }
}
