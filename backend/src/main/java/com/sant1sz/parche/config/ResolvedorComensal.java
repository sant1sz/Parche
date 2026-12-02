package com.sant1sz.parche.config;

import com.sant1sz.parche.exception.ComensalSinSesionException;
import com.sant1sz.parche.service.CookiesComensal;
import com.sant1sz.parche.service.MesaService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Convierte la cookie {@value CookiesComensal#NOMBRE} en un {@link ComensalActual} para los
 * controladores que lo piden como parámetro. Si no hay un lugar válido en una mesa, la petición
 * termina en 401 (ComensalSinSesionException). Es independiente de la sesión del personal.
 */
public class ResolvedorComensal implements HandlerMethodArgumentResolver {

    private final MesaService mesas;

    public ResolvedorComensal(MesaService mesas) {
        this.mesas = mesas;
    }

    @Override
    public boolean supportsParameter(MethodParameter parametro) {
        return ComensalActual.class.equals(parametro.getParameterType());
    }

    @Override
    public ComensalActual resolveArgument(
            MethodParameter parametro,
            ModelAndViewContainer contenedor,
            NativeWebRequest peticion,
            WebDataBinderFactory fabrica) {
        HttpServletRequest request = peticion.getNativeRequest(HttpServletRequest.class);
        Cookie[] cookies = request == null ? null : request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (CookiesComensal.NOMBRE.equals(cookie.getName())) {
                    return mesas.autenticar(cookie.getValue());
                }
            }
        }
        throw ComensalSinSesionException.sinMesa();
    }
}
