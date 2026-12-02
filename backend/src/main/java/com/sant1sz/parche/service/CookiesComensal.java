package com.sant1sz.parche.service;

import com.sant1sz.parche.config.PropiedadesSeguridad;
import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Cookie con el token del comensal: httpOnly (el JavaScript de la página no la lee), SameSite=Lax y
 * Secure fuera de desarrollo local. Dura 12 horas; cerrar el navegador o cambiar de pestaña no la
 * borra, así que la persona recupera su lugar al volver a la mesa.
 */
@Component
public class CookiesComensal {

    public static final String NOMBRE = "parche_comensal";
    public static final Duration DURACION = Duration.ofHours(12);

    private final PropiedadesSeguridad propiedades;

    public CookiesComensal(PropiedadesSeguridad propiedades) {
        this.propiedades = propiedades;
    }

    public ResponseCookie cookie(String token) {
        return base(token).maxAge(DURACION).build();
    }

    public ResponseCookie cookieVencida() {
        return base("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String valor) {
        return ResponseCookie.from(NOMBRE, valor)
                .httpOnly(true)
                .secure(propiedades.cookieSegura())
                .sameSite("Lax")
                .path("/");
    }
}
