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

/**
 * Freno a la fuerza bruta, en 15 minutos: 5 fallos por correo desde una IP, 30 por correo sumando
 * todas las IP y 20 por IP. Las pruebas del límite por IP usan direcciones públicas de documentación
 * (203.0.113.0/24 y 198.51.100.0/24); las demás, IP privadas, que no cuentan para ese límite.
 */
@DisplayName("Límite de intentos de ingreso")
class LimiteDeIntentosTest extends IntegracionTest {

    private static final String MESERO = UsuariosDemo.CORREO_MESERO;
    private static final String INEXISTENTE = "nadie@cafelaceiba.example";

    @Test
    @DisplayName("5 fallos con un correo desde una IP bloquean esa IP para ese correo, aun con la contraseña correcta")
    void porCorreoEIp() throws Exception {
        String ip = "10.2.0.1";
        fallar(MESERO, LimitadorIntentos.MAXIMO_POR_CORREO_E_IP, ip);

        MockHttpServletResponse bloqueado = intentarIngreso(MESERO, CONTRASENA_DEMO, ip).getResponse();
        assertThat(bloqueado.getStatus()).isEqualTo(429);
        assertThat(bloqueado.getContentAsString()).contains("\"codigo\":\"DEMASIADOS_INTENTOS\"");
        assertThat(Long.parseLong(bloqueado.getHeader(HttpHeaders.RETRY_AFTER)))
                .isBetween(1L, LimitadorIntentos.VENTANA.toSeconds());

        reloj.avanzar(LimitadorIntentos.VENTANA.plusSeconds(1));
        assertThat(estado(MESERO, CONTRASENA_DEMO, ip)).isEqualTo(200);
    }

    @Test
    @DisplayName("quien falla desde una IP no bloquea a la persona real, que ingresa desde otra")
    void noBloqueaALaPersonaReal() throws Exception {
        fallar(MESERO, LimitadorIntentos.MAXIMO_POR_CORREO_E_IP, "10.3.0.1");

        assertThat(estado(MESERO, CONTRASENA_DEMO, "10.3.0.1")).isEqualTo(429);
        assertThat(estado(MESERO, CONTRASENA_DEMO, "10.3.0.2")).isEqualTo(200);
    }

    @Test
    @DisplayName("un correo que no existe se bloquea igual: el 429 no revela qué correos existen")
    void correoInexistente() throws Exception {
        fallar(MESERO, LimitadorIntentos.MAXIMO_POR_CORREO_E_IP, "10.4.0.1");
        fallar(INEXISTENTE, LimitadorIntentos.MAXIMO_POR_CORREO_E_IP, "10.4.0.2");

        MockHttpServletResponse existente = intentarIngreso(MESERO, "otra-mas", "10.4.0.1").getResponse();
        MockHttpServletResponse noExiste = intentarIngreso(INEXISTENTE, "otra-mas", "10.4.0.2").getResponse();

        assertThat(noExiste.getStatus()).isEqualTo(existente.getStatus()).isEqualTo(429);
        assertThat(sinMarcaTiempo(noExiste)).isEqualTo(sinMarcaTiempo(existente));
    }

    @Test
    @DisplayName("30 fallos con un correo repartidos entre muchas IP lo bloquean en todas")
    void porCorreoEnTodasLasIp() throws Exception {
        for (int i = 1; i <= LimitadorIntentos.MAXIMO_POR_CORREO; i++) {
            assertThat(estado(MESERO, "no-es", "10.5." + (i / 200) + "." + (i % 200 + 1))).isEqualTo(401);
        }

        assertThat(estado(MESERO, CONTRASENA_DEMO, "10.5.9.9")).as("desde una IP nueva").isEqualTo(429);
        reloj.avanzar(LimitadorIntentos.VENTANA.plusSeconds(1));
        assertThat(estado(MESERO, CONTRASENA_DEMO, "10.5.9.9")).isEqualTo(200);
    }

    @Test
    @DisplayName("un ingreso correcto reinicia el contador de ese correo desde esa IP")
    void exitoReiniciaCorreoEIp() throws Exception {
        String ip = "10.6.0.1";
        fallar(MESERO, LimitadorIntentos.MAXIMO_POR_CORREO_E_IP - 1, ip);
        assertThat(estado(MESERO, CONTRASENA_DEMO, ip)).isEqualTo(200);

        fallar(MESERO, LimitadorIntentos.MAXIMO_POR_CORREO_E_IP - 1, ip);
        assertThat(estado(MESERO, "otra-mas", ip)).as("vuelve a contar desde cero").isEqualTo(401);
    }

    @Test
    @DisplayName("tras 20 fallos desde una IP pública, esa IP queda bloqueada aunque cambie de correo; las demás no")
    void porIp() throws Exception {
        String ip = "203.0.113.5";
        for (int i = 0; i < LimitadorIntentos.MAXIMO_POR_IP; i++) {
            assertThat(estado("intento-" + i + "@cafelaceiba.example", "no-es", ip)).isEqualTo(401);
        }

        assertThat(estado(UsuariosDemo.CORREO_DUENO, CONTRASENA_DEMO, ip))
                .as("la IP bloqueada no entra ni con datos correctos")
                .isEqualTo(429);
        assertThat(estado(UsuariosDemo.CORREO_DUENO, CONTRASENA_DEMO, "203.0.113.6")).as("otra IP sí").isEqualTo(200);

        reloj.avanzar(LimitadorIntentos.VENTANA.plus(Duration.ofSeconds(1)));
        assertThat(estado(UsuariosDemo.CORREO_DUENO, CONTRASENA_DEMO, ip)).isEqualTo(200);
    }

    @Test
    @DisplayName("un ingreso correcto no reinicia el contador de la IP")
    void exitoNoReiniciaIp() throws Exception {
        String ip = "198.51.100.6";
        for (int i = 0; i < LimitadorIntentos.MAXIMO_POR_IP - 1; i++) {
            estado("intento-" + i + "@cafelaceiba.example", "no-es", ip);
        }
        assertThat(estado(UsuariosDemo.CORREO_COCINA, CONTRASENA_DEMO, ip)).isEqualTo(200);
        estado("uno-mas@cafelaceiba.example", "no-es", ip);

        assertThat(estado(UsuariosDemo.CORREO_COCINA, CONTRASENA_DEMO, ip)).isEqualTo(429);
    }

    @Test
    @DisplayName("una IP privada o de loopback no se bloquea por IP: es la de un proxy que comparten todos")
    void ipDeProxyNoSeBloquea() throws Exception {
        for (String proxy : new String[] {"127.0.0.1", "::1", "172.18.0.3"}) {
            for (int i = 0; i < LimitadorIntentos.MAXIMO_POR_IP + 5; i++) {
                estado("intento-" + i + "@cafelaceiba.example", "no-es", proxy);
            }
            assertThat(estado(UsuariosDemo.CORREO_DUENO, CONTRASENA_DEMO, proxy))
                    .as("desde %s el personal sigue pudiendo ingresar", proxy)
                    .isEqualTo(200);
            limitador.reiniciar();
        }
    }

    private int estado(String correo, String contrasena, String ip) throws Exception {
        return intentarIngreso(correo, contrasena, ip).getResponse().getStatus();
    }

    /** {@code veces} intentos fallidos con ese correo desde esa IP. */
    private void fallar(String correo, int veces, String ip) throws Exception {
        for (int i = 1; i <= veces; i++) {
            assertThat(estado(correo, "contrasena-incorrecta", ip)).isEqualTo(401);
        }
    }

    /** Cuerpo de la respuesta sin la marca de tiempo, para comparar dos respuestas. */
    private static String sinMarcaTiempo(MockHttpServletResponse respuesta) throws Exception {
        return respuesta.getContentAsString().replaceAll("\"marcaTiempo\":\"[^\"]*\"", "");
    }
}
