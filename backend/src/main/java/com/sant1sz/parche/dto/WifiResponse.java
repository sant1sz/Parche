package com.sant1sz.parche.dto;

import java.util.List;

/**
 * La red Wi-Fi del negocio para "Compartir el Wi-Fi": solo para comensales confirmados y el personal.
 *
 * @param clave null si la red es abierta
 * @param qr    los módulos del código QR, fila por fila ("1" oscuro, "0" claro), sin margen
 */
public record WifiResponse(String red, String clave, List<String> qr) {

    /** Sin la clave: que nunca termine en un registro. */
    @Override
    public String toString() {
        return "WifiResponse[red=" + red + ", clave=" + (clave == null ? "null" : "***") + "]";
    }
}
