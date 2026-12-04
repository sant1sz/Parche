package com.sant1sz.parche.dto;

import com.sant1sz.parche.model.EstadoPago;
import com.sant1sz.parche.model.MetodoPago;
import java.time.Instant;
import java.util.List;

/**
 * La cuenta de una mesa vista por el mesero. Montos en pesos.
 *
 * @param pagada     todo lo consumido está cubierto por pagos confirmados (quien no consumió nada no
 *                   necesita pago)
 * @param rechazados pagos que el mesero marcó como "No llegó" (historial)
 */
public record CuentaMesaResponse(
        long total,
        long pagado,
        long porConfirmar,
        long pendiente,
        boolean pagada,
        List<Parte> partes,
        List<PagoMesa> pagos,
        List<Rechazado> rechazados) {

    public enum EstadoParte { SIN_PAGAR, POR_CONFIRMAR, PAGADO }

    /** Solo las personas con consumo: quien no pidió nada no tiene parte. */
    public record Parte(Long idComensal, String nombre, boolean retirado, long consumo, EstadoParte estado) {
    }

    public record PagoMesa(
            Long id, EstadoPago estado, MetodoPago metodo, String pagador, List<String> cubre, long monto, long propina,
            Instant avisadoEn) {
    }

    public record Rechazado(String pagador, List<String> cubria, long monto, MetodoPago metodo, Instant rechazadoEn) {
    }
}
