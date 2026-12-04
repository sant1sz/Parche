package com.sant1sz.parche.dto;

import com.sant1sz.parche.model.EstadoSesion;
import java.util.List;

/**
 * La mesa vista por uno de sus comensales.
 *
 * @param yo          el comensal que pregunta; {@code confirmado} indica si sus pedidos ya llegan a la cocina
 * @param comensales  quienes están en la mesa (sin los retirados), en orden de llegada, incluido él
 * @param hayWifi     el negocio tiene Wi-Fi para clientes (sin la red ni la clave: esas, en /api/comensal/wifi)
 */
public record SesionComensalResponse(
        Long idSesion,
        EstadoSesion estado,
        MesaResumen mesa,
        NegocioResumenResponse negocio,
        Yo yo,
        List<Persona> comensales,
        boolean hayWifi) {

    public record MesaResumen(Long id, int numero) {
    }

    public record Yo(Long id, String nombre, int orden, boolean confirmado) {
    }

    public record Persona(Long id, String nombre, int orden) {
    }
}
