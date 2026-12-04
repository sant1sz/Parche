package com.sant1sz.parche.dto;

/**
 * Una mesa del negocio para "Abrir mesa".
 *
 * @param libre no tiene una sesión vigente: el mesero la puede abrir
 */
public record MesaDelLocalResponse(Long idMesa, int numero, boolean libre) {
}
