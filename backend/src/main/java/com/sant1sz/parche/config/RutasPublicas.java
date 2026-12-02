package com.sant1sz.parche.config;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Rutas que no exigen la sesión del personal. En ellas además se ignora esa cookie: una cookie
 * vencida en el navegador de un mesero no debe impedirle ver el menú público ni volver a ingresar o
 * salir. Las de {@code /api/comensal/**} exigen el token del comensal, que valida ResolvedorComensal.
 */
public final class RutasPublicas {

    private static final PathPatternRequestMatcher.Builder RUTAS = PathPatternRequestMatcher.withDefaults();

    public static final RequestMatcher TODAS = new OrRequestMatcher(List.of(
            RUTAS.matcher(HttpMethod.POST, "/api/auth/ingresar"),
            RUTAS.matcher(HttpMethod.POST, "/api/auth/salir"),
            RUTAS.matcher(HttpMethod.GET, "/api/negocios/*/menu"),
            RUTAS.matcher(HttpMethod.HEAD, "/api/negocios/*/menu"),
            RUTAS.matcher(HttpMethod.GET, "/api/mesas/*"),
            RUTAS.matcher(HttpMethod.HEAD, "/api/mesas/*"),
            RUTAS.matcher(HttpMethod.POST, "/api/mesas/*/comensales"),
            // Lo del comensal no usa la sesión del personal: lo protege su propia cookie (ResolvedorComensal).
            RUTAS.matcher("/api/comensal/**"),
            RUTAS.matcher("/error")));

    private RutasPublicas() {
    }

    public static boolean es(HttpServletRequest request) {
        return TODAS.matches(request);
    }
}
