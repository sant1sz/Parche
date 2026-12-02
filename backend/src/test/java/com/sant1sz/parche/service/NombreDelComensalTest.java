package com.sant1sz.parche.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.DisplayName;

/** Cómo queda el nombre con el que alguien entra a la mesa. Sin Spring ni base de datos. */
@DisplayName("Nombre del comensal")
class NombreDelComensalTest {

    @ParameterizedTest(name = "\"{0}\" queda \"{1}\"")
    @DisplayName("lo escrito en minúscula empieza con mayúscula, respetando tildes, ñ y nombres compuestos")
    @CsvSource(delimiter = '|', value = {
            "beto|Beto",
            "maría josé|María José",
            "ñoño|Ñoño",
            "álvaro|Álvaro",
            "ana-maría|Ana-María",
            "juan de la cruz|Juan De La Cruz",
            "  beto    pérez  |Beto Pérez",
    })
    void minusculas(String escrito, String esperado) {
        assertThat(MesaService.limpiarNombre(escrito)).isEqualTo(esperado);
    }

    @ParameterizedTest(name = "\"{0}\" queda igual")
    @DisplayName("lo que ya trae mayúsculas a propósito queda igual")
    @CsvSource(delimiter = '|', value = {
            "DJ",
            "McDonald",
            "BETO",
            "Ana María",
            "José-Luis",
            "La Mona",
    })
    void mayusculasAProposito(String escrito) {
        assertThat(MesaService.limpiarNombre(escrito)).isEqualTo(escrito);
    }

    @ParameterizedTest(name = "\"{0}\" queda \"{1}\"")
    @DisplayName("en un nombre mixto, solo cambian las palabras escritas todas en minúscula")
    @CsvSource(delimiter = '|', value = {
            "dj Beto|Dj Beto",
            "ana McDonald|Ana McDonald",
            "maría-JOSÉ|María-JOSÉ",
    })
    void mixtos(String escrito, String esperado) {
        assertThat(MesaService.limpiarNombre(escrito)).isEqualTo(esperado);
    }
}
