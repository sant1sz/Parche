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
            "  beto    pérez  |Beto Pérez",
    })
    void minusculas(String escrito, String esperado) {
        assertThat(MesaService.limpiarNombre(escrito)).isEqualTo(esperado);
    }

    @ParameterizedTest(name = "\"{0}\" queda \"{1}\"")
    @DisplayName("las partículas en medio del nombre quedan en minúscula; la primera palabra siempre lleva mayúscula")
    @CsvSource(delimiter = '|', value = {
            "juan de la cruz|Juan de la Cruz",
            "maría del carmen|María del Carmen",
            "pedro de los ríos|Pedro de los Ríos",
            "ana de las mercedes|Ana de las Mercedes",
            "juan y maría|Juan y María",
            "ana e isabel|Ana e Isabel",
            "de la torre|De la Torre",
            "de la Torre|De la Torre",
            "la mona|La Mona",
            "del valle|Del Valle",
            "Juan De La Cruz|Juan De La Cruz",
    })
    void particulas(String escrito, String esperado) {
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
