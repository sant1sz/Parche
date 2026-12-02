package com.sant1sz.parche.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.json.JsonMapper;

/**
 * Respuestas 401 y 403 de la cadena de seguridad, con el mismo cuerpo que el resto de errores de la
 * API (exception/ManejadorErrores, RFC 9457) y en español.
 */
public class RespuestasSeguridad implements AuthenticationEntryPoint, AccessDeniedHandler {

    public static final String TITULO_401 = "No autenticado";
    public static final String DETALLE_401 = "Debes iniciar sesión para continuar.";
    public static final String TITULO_403 = "Acceso denegado";
    public static final String DETALLE_403 = "No tienes permiso para hacer esta operación.";

    private final JsonMapper json;

    public RespuestasSeguridad(JsonMapper json) {
        this.json = json;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException e)
            throws IOException {
        escribir(request, response, HttpStatus.UNAUTHORIZED, TITULO_401, DETALLE_401, "NO_AUTENTICADO");
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException e)
            throws IOException {
        escribir(request, response, HttpStatus.FORBIDDEN, TITULO_403, DETALLE_403, "ACCESO_DENEGADO");
    }

    private void escribir(HttpServletRequest request, HttpServletResponse response, HttpStatus status,
                          String titulo, String detalle, String codigo) throws IOException {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("title", titulo);
        cuerpo.put("status", status.value());
        cuerpo.put("detail", detalle);
        cuerpo.put("instance", request.getRequestURI());
        cuerpo.put("codigo", codigo);
        cuerpo.put("marcaTiempo", Instant.now().toString());

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        json.writeValue(response.getWriter(), cuerpo);
    }
}
