package com.sant1sz.parche.exception;

import java.util.List;

/**
 * La mesa lleva más de 2 horas sin actividad y tiene algo pendiente: puede que el grupo anterior se haya
 * ido sin pagar y que quien escaneó sea de otro grupo. Antes de confirmar a alguien (o de abrirla), el
 * mesero decide: es el mismo grupo, o es uno nuevo y se cierra la sesión anterior. Responde 409
 * (PENDIENTES_DE_ANTES) con la misma lista que al cerrar y la sesión de la que se trata.
 */
public class PendientesDeAntesException extends CierreConPendientesException {

    private final Long idSesion;

    public PendientesDeAntesException(
            Long idSesion, int numeroMesa, List<SinPagar> sinPagar, int pagosPorConfirmar, int pedidosSinEntregar) {
        super("La mesa " + numeroMesa + " tiene pendientes de antes. Revísala antes de seguir.",
                sinPagar, pagosPorConfirmar, pedidosSinEntregar);
        this.idSesion = idSesion;
    }

    public Long getIdSesion() {
        return idSesion;
    }
}
