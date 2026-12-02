package com.sant1sz.parche.config;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;

/**
 * Toma el JWT de la cabecera {@code Authorization: Bearer} o, si no viene, de la cookie
 * {@value PropiedadesSeguridad#NOMBRE_COOKIE}. En las rutas públicas no toma ninguno.
 */
public class ResolvedorToken implements BearerTokenResolver {

    /** Atributo de la petición que marca que el token llegó en la cookie (solo esos se renuevan). */
    public static final String DESDE_COOKIE = ResolvedorToken.class.getName() + ".desdeCookie";

    private final DefaultBearerTokenResolver cabecera = new DefaultBearerTokenResolver();

    @Override
    public String resolve(HttpServletRequest request) {
        if (RutasPublicas.es(request)) {
            return null;
        }
        String token = cabecera.resolve(request);
        if (token != null) {
            return token;
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (PropiedadesSeguridad.NOMBRE_COOKIE.equals(cookie.getName()) && !cookie.getValue().isBlank()) {
                request.setAttribute(DESDE_COOKIE, Boolean.TRUE);
                return cookie.getValue();
            }
        }
        return null;
    }
}
