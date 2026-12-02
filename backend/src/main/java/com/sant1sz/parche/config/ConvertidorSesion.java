package com.sant1sz.parche.config;

import com.sant1sz.parche.repository.UsuarioRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/**
 * Convierte un JWT válido en la sesión de una persona del personal, leyendo el usuario de la base.
 * Si fue desactivado (o su negocio), la sesión deja de valer de inmediato; si le cambiaron el rol,
 * se usa el rol nuevo sin tener que volver a ingresar.
 */
public class ConvertidorSesion implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UsuarioRepository usuarios;

    public ConvertidorSesion(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        long id;
        try {
            id = Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new InvalidBearerTokenException("La sesión no es válida.");
        }
        return usuarios.buscarActivo(id)
                .map(usuario -> new AutenticacionPersonal(UsuarioAutenticado.de(usuario), jwt))
                .orElseThrow(() -> new InvalidBearerTokenException("La sesión ya no es válida."));
    }
}
