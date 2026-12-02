package com.sant1sz.parche.config;

import com.sant1sz.parche.service.ServicioTokens;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Renovación deslizante de la sesión: si el token de la cookie ya pasó la mitad de su vida, la
 * respuesta trae una cookie nueva con un token fresco. No hay tokens de renovación aparte.
 *
 * <p>Va después del filtro que valida el token, así que solo renueva sesiones válidas de usuarios
 * activos. Se registra solo en la cadena de seguridad, no como filtro global.
 */
public class FiltroRenovacion extends OncePerRequestFilter {

    private final ServicioTokens tokens;

    public FiltroRenovacion(ServicioTokens tokens) {
        this.tokens = tokens;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion instanceof AutenticacionPersonal sesion
                && Boolean.TRUE.equals(request.getAttribute(ResolvedorToken.DESDE_COOKIE))
                && tokens.debeRenovarse(sesion.getCredentials())) {
            // Antes de seguir con la cadena: después la respuesta puede estar ya enviada.
            response.addHeader(HttpHeaders.SET_COOKIE, tokens.cookie(tokens.emitir(sesion.getPrincipal())).toString());
        }
        chain.doFilter(request, response);
    }
}
