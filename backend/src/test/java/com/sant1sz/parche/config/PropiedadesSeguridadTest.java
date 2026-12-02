package com.sant1sz.parche.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Sin una clave JWT válida la aplicación no arranca, y el mensaje dice qué falta. */
@DisplayName("Clave de los JWT")
class PropiedadesSeguridadTest {

    @Test
    @DisplayName("falta, no es Base64 o es corta: falla con un mensaje claro")
    void claveInvalida() {
        assertThatThrownBy(() -> propiedades("").clave()).hasMessageContaining("Falta JWT_SECRETO");
        assertThatThrownBy(() -> propiedades("no es base64 !!").clave()).hasMessageContaining("Base64");
        String corta = Base64.getEncoder().encodeToString(new byte[16]);
        assertThatThrownBy(() -> propiedades(corta).clave()).hasMessageContaining("16 bytes");
    }

    @Test
    @DisplayName("una clave de 32 bytes en Base64 sirve para HS256")
    void claveValida() {
        String clave = Base64.getEncoder().encodeToString(new byte[32]);
        assertThat(propiedades(clave).clave().getAlgorithm()).isEqualTo("HmacSHA256");
    }

    private static PropiedadesSeguridad propiedades(String secreto) {
        return new PropiedadesSeguridad(secreto, Duration.ofHours(12), true);
    }
}
