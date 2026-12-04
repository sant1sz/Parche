package com.sant1sz.parche.controller;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.WifiNegocioRequest;
import com.sant1sz.parche.dto.WifiNegocioResponse;
import com.sant1sz.parche.dto.WifiResponse;
import com.sant1sz.parche.service.WifiService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * El Wi-Fi para los clientes. El dueño lo configura; el personal lo comparte desde su celular. Las
 * respuestas llevan la clave: no se guardan en ningún caché. Para el comensal, ComensalController.
 */
@RestController
public class WifiController {

    private final WifiService wifi;

    public WifiController(WifiService wifi) {
        this.wifi = wifi;
    }

    @GetMapping("/api/negocio/wifi")
    @PreAuthorize("hasRole('DUENO')")
    public ResponseEntity<WifiNegocioResponse> obtener(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return sinCache(wifi.obtener(usuario));
    }

    /** La red y la clave (vacía: red abierta). Los errores nunca repiten la clave. */
    @PutMapping("/api/negocio/wifi")
    @PreAuthorize("hasRole('DUENO')")
    public ResponseEntity<WifiNegocioResponse> guardar(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @RequestBody WifiNegocioRequest solicitud) {
        return sinCache(wifi.guardar(usuario, solicitud));
    }

    @DeleteMapping("/api/negocio/wifi")
    @PreAuthorize("hasRole('DUENO')")
    public ResponseEntity<WifiNegocioResponse> borrar(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return sinCache(wifi.borrar(usuario));
    }

    /** "Compartir el Wi-Fi" desde el celular del personal. 404 si el negocio no tiene. */
    @GetMapping("/api/personal/wifi")
    @PreAuthorize("hasAnyRole('MESERO', 'DUENO', 'COCINA')")
    public ResponseEntity<WifiResponse> paraPersonal(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return sinCache(wifi.paraPersonal(usuario));
    }

    static <T> ResponseEntity<T> sinCache(T cuerpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cuerpo);
    }
}
