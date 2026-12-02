package com.sant1sz.parche.config;

import com.sant1sz.parche.dto.NegocioResumenResponse;
import com.sant1sz.parche.model.Rol;
import com.sant1sz.parche.model.Usuario;

/**
 * Persona del personal con sesión. Se arma en cada petición leyendo el usuario de la base, así que
 * el rol y el estado son siempre los actuales. Se recibe en los controladores con
 * {@code @AuthenticationPrincipal}.
 */
public record UsuarioAutenticado(Long id, String nombre, String correo, Rol rol, NegocioResumenResponse negocio) {

    public static UsuarioAutenticado de(Usuario usuario) {
        return new UsuarioAutenticado(
                usuario.getId(),
                usuario.getNombre(),
                usuario.getCorreo(),
                usuario.getRol(),
                NegocioResumenResponse.de(usuario.getNegocio()));
    }

    public Long idNegocio() {
        return negocio.id();
    }
}
