package com.sant1sz.parche.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("El nombre de una parte aparte (pedir después de pagar)")
class NombreDeNuevaParteTest {

    @Test
    @DisplayName("Ana pasa a \"Ana (2)\"; si ya existe, \"Ana (3)\"")
    void siguiente() {
        assertThat(MeseroService.nombreDeNuevaParte("Ana", List.of("Ana"))).isEqualTo("Ana (2)");
        assertThat(MeseroService.nombreDeNuevaParte("Ana", List.of("Ana", "Ana (2)"))).isEqualTo("Ana (3)");
    }

    @Test
    @DisplayName("de \"Ana (2)\" también sale el siguiente de Ana, no \"Ana (2) (2)\"")
    void desdeUnaParte() {
        assertThat(MeseroService.nombreDeNuevaParte("Ana (2)", List.of("Ana", "Ana (2)"))).isEqualTo("Ana (3)");
    }

    @Test
    @DisplayName("un nombre largo se recorta para que el número quepa en 40 caracteres")
    void nombreLargo() {
        String largo = "María Fernanda de los Ángeles Restrepo O";
        assertThat(largo).hasSize(40);
        String parte = MeseroService.nombreDeNuevaParte(largo, List.of(largo));
        assertThat(parte).hasSizeLessThanOrEqualTo(40).endsWith(" (2)").startsWith("María Fernanda de los Ángeles Restre");
        assertThat(MeseroService.nombreDeNuevaParte(largo, List.of(largo, parte))).hasSizeLessThanOrEqualTo(40).endsWith(" (3)");
    }

    @Test
    @DisplayName("\"Ana (2)\" y \"Ana (3)\" son partes de Ana (y de \"Ana (2)\"); \"Ana\", \"Ana (1)\" o \"Anita (2)\", no")
    void esParteDe() {
        assertThat(MeseroService.esParteDe("Ana (2)", "Ana")).isTrue();
        assertThat(MeseroService.esParteDe("Ana (3)", "Ana (2)")).isTrue();
        assertThat(MeseroService.esParteDe("Ana", "Ana")).isFalse();
        assertThat(MeseroService.esParteDe("Ana (1)", "Ana")).isFalse();
        assertThat(MeseroService.esParteDe("Anita (2)", "Ana")).isFalse();
        assertThat(MeseroService.esParteDe("Ana (99999999999)", "Ana")).isFalse();
        String largo = "María Fernanda de los Ángeles Restrepo O";
        assertThat(MeseroService.esParteDe(MeseroService.nombreDeNuevaParte(largo, List.of(largo)), largo)).isTrue();
    }
}
