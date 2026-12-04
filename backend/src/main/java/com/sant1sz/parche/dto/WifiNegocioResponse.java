package com.sant1sz.parche.dto;

/**
 * El Wi-Fi del negocio para el dueño. {@code red} null: no lo ha configurado. {@code demo}: un negocio
 * demo, donde lo que se guarde es de prueba.
 */
public record WifiNegocioResponse(String red, String clave, boolean demo) {

    @Override
    public String toString() {
        return "WifiNegocioResponse[red=" + red + ", clave=" + (clave == null ? "null" : "***") + ", demo=" + demo + "]";
    }
}
