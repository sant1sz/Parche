package com.sant1sz.parche.model;

/** Tema visual de un negocio (docs/diseno). En la base se guarda en minúsculas: "noche" o "dia". */
public enum Tema {
    NOCHE("noche"),
    DIA("dia");

    private final String valor;

    Tema(String valor) {
        this.valor = valor;
    }

    public String valor() {
        return valor;
    }

    public static Tema desdeValor(String valor) {
        for (Tema tema : values()) {
            if (tema.valor.equals(valor)) {
                return tema;
            }
        }
        throw new IllegalArgumentException("Tema desconocido: " + valor);
    }
}
