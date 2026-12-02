package com.sant1sz.parche.config;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** Autenticación de una persona del personal a partir de su JWT. Su rol es ROLE_DUENO, ROLE_MESERO o ROLE_COCINA. */
public class AutenticacionPersonal extends AbstractAuthenticationToken {

    private final UsuarioAutenticado usuario;
    private final transient Jwt jwt;

    public AutenticacionPersonal(UsuarioAutenticado usuario, Jwt jwt) {
        super(List.of(new SimpleGrantedAuthority("ROLE_" + usuario.rol().name())));
        this.usuario = usuario;
        this.jwt = jwt;
        setAuthenticated(true);
    }

    @Override
    public UsuarioAutenticado getPrincipal() {
        return usuario;
    }

    @Override
    public Jwt getCredentials() {
        return jwt;
    }

    @Override
    public String getName() {
        return String.valueOf(usuario.id());
    }
}
