package com.sant1sz.parche.model;

import java.util.List;

/**
 * Estado de un llamado al mesero. Los valores coinciden con el CHECK de la tabla.
 * PENDIENTE: nadie respondió. EN_CAMINO: un mesero tocó "Voy". ATENDIDO: un mesero lo resolvió.
 * CANCELADO: el comensal ya no lo necesita. DESCARTADO: quitaron a la persona o se cerró la mesa.
 */
public enum EstadoLlamado {
    PENDIENTE,
    EN_CAMINO,
    ATENDIDO,
    CANCELADO,
    DESCARTADO;

    /** Los que el mesero todavía tiene que resolver. */
    public static final List<EstadoLlamado> ACTIVOS = List.of(PENDIENTE, EN_CAMINO);

    public boolean activo() {
        return ACTIVOS.contains(this);
    }
}
