package com.sant1sz.parche.dto;

/**
 * La red Wi-Fi para los clientes, como la escribe el dueño. Se valida en el servicio, no con
 * anotaciones, para que ningún error ni registro repita la clave.
 *
 * @param clave vacía o ausente: una red abierta
 */
public record WifiNegocioRequest(String red, String clave) {

    @Override
    public String toString() {
        return "WifiNegocioRequest[red=" + red + ", clave=" + (clave == null ? "null" : "***") + "]";
    }
}
