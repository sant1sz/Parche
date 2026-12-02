package com.sant1sz.parche.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.sant1sz.parche.IntegracionTest;
import com.sant1sz.parche.config.UsuariosDemo;
import com.sant1sz.parche.service.LimitadorIntentos;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MvcResult;

/** Freno a la fuerza bruta: 5 fallos por correo y 20 por IP en 15 minutos. */
@DisplayName("Límite de intentos de ingreso")
class LimiteDeIntentosTest extends IntegracionTest {

    private static final String MESERO = UsuariosDemo.CORREO_MESERO;

    @Test
    @DisplayName("tras 5 fallos con un correo, el sexto intento responde 429 aunque la contraseña sea correcta")
    void porCorreoExistente() throws Exception {
        fallar(MESERO, LimitadorIntentos.MAXIMO_POR_CORREO, "10.2.0.");

        MockHttpServletResponse bloqueado = intentarIngreso(MESERO, CONTRASENA_DEMO, "10.2.1.1").getResponse();
        assertThat(bloqueado.getStatus()).isEqualTo(429);
        assertThat(bloqueado.getContentAsString()).contains("\"codigo\":\"DEMASIADOS_INTENTOS\"");
        assertThat(Long.parseLong(bloqueado.getHeader(HttpHeaders.RETRY_AFTER)))
                .isBetween(1L, LimitadorIntentos.VENTANA.toSeconds());

        reloj.avanzar(LimitadorIntentos.VENTANA.plusSeconds(1));
        assertThat(intentarIngreso(MESERO, CONTRASENA_DEMO, "10.2.1.1").getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("un correo que no existe se bloquea igual: el 429 no revela qué correos existen")
    void porCorreoInexistente() throws Exception {
        String inexistente = "nadie@cafelaceiba.example";
        fallar(MESERO, LimitadorIntentos.MAXIMO_POR_CORREO, "10.3.0.");
        fallar(inexistente, LimitadorIntentos.MAXIMO_POR_CORREO, "10.3.1.");

        MockHttpServletResponse existente = intentarIngreso(MESERO, "otra-mas", "10.3.2.1").getResponse();
        MockHttpServletResponse noExiste = intentarIngreso(inexistente, "otra-mas", "10.3.2.2").getResponse();

        assertThat(noExiste.getStatus()).isEqualTo(existente.getStatus()).isEqualTo(429);
        assertThat(sinMarcaTiempo(noExiste)).isEqualTo(sinMarcaTiempo(existente));
    }

    @Test
    @DisplayName("un ingreso correcto reinicia el contador del correo")
    void exitoReiniciaCorreo() throws Exception {
        fallar(MESERO, LimitadorIntentos.MAXIMO_POR_CORREO - 1, "10.4.0.");
        assertThat(intentarIngreso(MESERO, CONTRASENA_DEMO, "10.4.1.1").getResponse().getStatus()).isEqualTo(200);

        fallar(MESERO, LimitadorIntentos.MAXIMO_POR_CORREO - 1, "10.4.2.");
        assertThat(intentarIngreso(MESERO, "otra-mas", "10.4.3.1").getResponse().getStatus())
                .as("vuelve a contar desde cero")
                .isEqualTo(401);
    }

    @Test
    @DisplayName("tras 20 fallos desde una IP, esa IP queda bloqueada aunque cambie de correo; las demás no")
    void porIp() throws Exception {
        String ip = "10.5.0.1";
        for (int i = 0; i < LimitadorIntentos.MAXIMO_POR_IP; i++) {
            MvcResult r = intentarIngreso("intento-" + i + "@cafelaceiba.example", "no-es", ip);
            assertThat(r.getResponse().getStatus()).isEqualTo(401);
        }

        assertThat(intentarIngreso(UsuariosDemo.CORREO_DUENO, CONTRASENA_DEMO, ip).getResponse().getStatus())
                .as("la IP bloqueada no entra ni con datos correctos")
                .isEqualTo(429);
        assertThat(intentarIngreso(UsuariosDemo.CORREO_DUENO, CONTRASENA_DEMO, "10.5.0.2").getResponse().getStatus())
                .as("otra IP sí entra")
                .isEqualTo(200);

        reloj.avanzar(LimitadorIntentos.VENTANA.plus(Duration.ofSeconds(1)));
        assertThat(intentarIngreso(UsuariosDemo.CORREO_DUENO, CONTRASENA_DEMO, ip).getResponse().getStatus())
                .as("pasada la ventana, la IP vuelve a entrar")
                .isEqualTo(200);
    }

    @Test
    @DisplayName("un ingreso correcto no reinicia el contador de la IP")
    void exitoNoReiniciaIp() throws Exception {
        String ip = "10.6.0.1";
        for (int i = 0; i < LimitadorIntentos.MAXIMO_POR_IP - 1; i++) {
            intentarIngreso("intento-" + i + "@cafelaceiba.example", "no-es", ip);
        }
        assertThat(intentarIngreso(UsuariosDemo.CORREO_COCINA, CONTRASENA_DEMO, ip).getResponse().getStatus())
                .isEqualTo(200);
        intentarIngreso("uno-mas@cafelaceiba.example", "no-es", ip);

        assertThat(intentarIngreso(UsuariosDemo.CORREO_COCINA, CONTRASENA_DEMO, ip).getResponse().getStatus())
                .isEqualTo(429);
    }

    /** {@code veces} intentos fallidos con ese correo, cada uno desde una IP distinta. */
    private void fallar(String correo, int veces, String prefijoIp) throws Exception {
        for (int i = 1; i <= veces; i++) {
            MvcResult r = intentarIngreso(correo, "contrasena-incorrecta", prefijoIp + i);
            assertThat(r.getResponse().getStatus()).isEqualTo(401);
        }
    }

    /** Cuerpo de la respuesta sin la marca de tiempo, para comparar dos respuestas. */
    private static String sinMarcaTiempo(MockHttpServletResponse respuesta) throws Exception {
        return respuesta.getContentAsString().replaceAll("\"marcaTiempo\":\"[^\"]*\"", "");
    }
}
