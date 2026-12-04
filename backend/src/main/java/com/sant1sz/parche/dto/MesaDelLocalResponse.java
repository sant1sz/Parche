package com.sant1sz.parche.dto;

/**
 * Una mesa del negocio para "Abrir mesa".
 *
 * @param libre             no tiene una sesión vigente: el mesero la puede abrir
 * @param idSesion          la sesión vigente; null si está libre
 * @param pendientesDeAntes su sesión lleva más de 2 horas sin actividad y tiene algo pendiente: el
 *                          mesero decide si es el mismo grupo o uno nuevo (y entonces cierra la anterior)
 */
public record MesaDelLocalResponse(Long idMesa, int numero, boolean libre, Long idSesion, boolean pendientesDeAntes) {
}
