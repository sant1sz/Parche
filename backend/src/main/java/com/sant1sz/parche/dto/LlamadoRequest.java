package com.sant1sz.parche.dto;

import com.sant1sz.parche.model.MotivoLlamado;

/** Llamar al mesero. @param motivo opcional: sin motivo, el mesero ve "Llamado". */
public record LlamadoRequest(MotivoLlamado motivo) {
}
