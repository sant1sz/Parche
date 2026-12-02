package com.sant1sz.parche.config;

import com.sant1sz.parche.dto.NegocioResumenResponse;

/**
 * Comensal con un lugar válido en una mesa, resuelto desde la cookie {@code parche_comensal}. Se
 * recibe como parámetro en los controladores de {@code /api/comensal/**} (ver ResolvedorComensal).
 */
public record ComensalActual(
        Long idComensal,
        Long idSesion,
        Long idMesa,
        int numeroMesa,
        NegocioResumenResponse negocio) {

    public Long idNegocio() {
        return negocio.id();
    }
}
