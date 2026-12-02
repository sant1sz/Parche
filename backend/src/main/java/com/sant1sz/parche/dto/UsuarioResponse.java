package com.sant1sz.parche.dto;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.model.Rol;

/** La persona del personal que tiene la sesión. */
public record UsuarioResponse(Long id, String nombre, String correo, Rol rol, NegocioResumenResponse negocio) {

    public static UsuarioResponse de(UsuarioAutenticado usuario) {
        return new UsuarioResponse(usuario.id(), usuario.nombre(), usuario.correo(), usuario.rol(), usuario.negocio());
    }
}
