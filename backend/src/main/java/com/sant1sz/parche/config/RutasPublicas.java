package com.sant1sz.parche.config;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Rutas que no exigen sesión. En ellas además se ignora la cookie: una cookie vencida en el
 * navegador de un mesero no debe impedirle ver el menú público ni volver a ingresar o salir.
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
            RUTAS.matcher("/error")));

    private RutasPublicas() {
    }

    public static boolean es(HttpServletRequest request) {
        return TODAS.matches(request);
    }
}
