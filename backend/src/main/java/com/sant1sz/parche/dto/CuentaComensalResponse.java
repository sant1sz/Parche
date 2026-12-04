package com.sant1sz.parche.dto;

import com.sant1sz.parche.model.EstadoPago;
import com.sant1sz.parche.model.EstadoSesion;
import com.sant1sz.parche.model.MetodoPago;
import java.util.List;

/**
 * La cuenta de la mesa vista por un comensal. Montos en pesos.
 *
 * @param partes        cada persona con lo que consumió y si ya está cubierta: todas las de la mesa
 *                      y, de las que el mesero quitó, las que consumieron algo
 * @param totalMesa     todo lo consumido (pedidos que la cocina vio y no se cancelaron)
 * @param pagado        lo cubierto por pagos confirmados
 * @param porConfirmar  lo cubierto por pagos que el mesero todavía no confirma
 * @param pendiente     lo que nadie ha pagado
 * @param breb          cómo pagar por Bre-B; {@code null} si el negocio no tiene llave ni QR
 */
public record CuentaComensalResponse(
        EstadoSesion estado,
        Long idYo,
        boolean demo,
        List<Parte> partes,
        long totalMesa,
        long pagado,
        long porConfirmar,
        long pendiente,
        Breb breb) {

    /** {@code cobertura}: {@code null} si nadie ha pagado esta parte. */
    public record Parte(
            Long idComensal,
            String nombre,
            int orden,
            boolean yo,
            boolean retirado,
            long consumo,
            List<LineaCuentaResponse> lineas,
            Cobertura cobertura) {
    }

    public record Cobertura(Long idPago, EstadoPago estado, MetodoPago metodo, Long idPagador, String pagador) {
    }

    public record Breb(String llave, String titular, boolean tieneQr) {
    }
}
