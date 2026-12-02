package com.sant1sz.parche.model;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Guarda {@link Tema} como "noche" o "dia", igual que el CHECK de la tabla negocio. */
@Converter(autoApply = true)
public class TemaConverter implements AttributeConverter<Tema, String> {

    @Override
    public String convertToDatabaseColumn(Tema tema) {
        return tema == null ? null : tema.valor();
    }

    @Override
    public Tema convertToEntityAttribute(String valor) {
        return valor == null ? null : Tema.desdeValor(valor);
    }
}
