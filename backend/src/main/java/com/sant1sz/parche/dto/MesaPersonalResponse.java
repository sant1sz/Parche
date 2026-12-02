package com.sant1sz.parche.dto;

import com.sant1sz.parche.model.EstadoSesion;
import java.time.Instant;
import java.util.List;

/**
 * Una mesa con su sesión activa, vista por el personal.
 *
 * @param revisar     lleva más de 2 horas sin actividad: el mesero debería revisar si sigue ocupada
 * @param porConfirmar cuántos comensales esperan que el mesero confirme que están en la mesa
 * @param comensales  quienes están en la mesa (sin los retirados), en orden de llegada
 */
public record MesaPersonalResponse(
        Long idSesion,
        int numeroMesa,
        EstadoSesion estado,
        Instant abiertaEn,
        Instant ultimaActividadEn,
        boolean revisar,
        int porConfirmar,
        List<Comensal> comensales) {

    public record Comensal(Long id, String nombre, int orden, boolean confirmado) {
    }
}
