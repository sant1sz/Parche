package com.sant1sz.parche.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sant1sz.parche.IntegracionTest;
import com.sant1sz.parche.config.PropiedadesSeguridad;
import com.sant1sz.parche.config.UsuariosDemo;
import com.sant1sz.parche.model.Rol;
import com.sant1sz.parche.model.Usuario;
import com.sant1sz.parche.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MvcResult;

@DisplayName("Ingreso del personal")
class IngresoControllerTest extends IntegracionTest {

    private static final Duration DURACION = Duration.ofHours(12);

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private JwtEncoder encoderDeLaApp;

    @Autowired
    private EntityManager em;

    @Nested
    @DisplayName("POST /api/auth/ingresar")
    class Ingresar {

        @Test
        @DisplayName("con datos correctos devuelve el usuario y una cookie httpOnly, Secure y SameSite=Lax")
        void ingresoCorrecto() throws Exception {
            mockMvc.perform(post("/api/auth/ingresar")
                            .contentType("application/json")
                            .content("""
                                    {"correo": "%s", "contrasena": "%s"}
                                    """.formatted(UsuariosDemo.CORREO_DUENO, CONTRASENA_DEMO)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.rol").value("DUENO"))
                    .andExpect(jsonPath("$.correo").value(UsuariosDemo.CORREO_DUENO))
                    .andExpect(jsonPath("$.negocio.nombre").value("Café La Ceiba"))
                    .andExpect(jsonPath("$.negocio.demo").value(true))
                    .andExpect(jsonPath("$.negocio.tema").value("noche"))
                    .andExpect(jsonPath("$.token").doesNotExist())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.allOf(
                            org.hamcrest.Matchers.startsWith(PropiedadesSeguridad.NOMBRE_COOKIE + "="),
                            org.hamcrest.Matchers.containsString("HttpOnly"),
                            org.hamcrest.Matchers.containsString("Secure"),
                            org.hamcrest.Matchers.containsString("SameSite=Lax"),
                            org.hamcrest.Matchers.containsString("Path=/"),
                            org.hamcrest.Matchers.containsString("Max-Age=43200"))));
        }

        @Test
        @DisplayName("el correo no distingue mayúsculas")
        void correoSinMayusculas() throws Exception {
            assertThat(ingresar("Mesero@CafeLaCeiba.EXAMPLE", CONTRASENA_DEMO)).isNotNull();
        }

        @Test
        @DisplayName("contraseña incorrecta, correo inexistente y usuario o negocio inactivos responden igual")
        void mismaRespuestaParaTodoError() throws Exception {
            Usuario inactivo = crearUsuario(Rol.MESERO, "contrasena-correcta");
            inactivo.desactivar();
            Usuario deNegocioInactivo = crearUsuario(Rol.COCINA, "contrasena-correcta");
            usuarios.flush();
            jdbc.update("update negocio set activo = false where id = ?", deNegocioInactivo.getNegocio().getId());
            // El update fue por SQL: que JPA no siga usando la copia del negocio que ya tenía cargada.
            em.clear();

            List<MvcResult> respuestas = List.of(
                    intentarIngreso(UsuariosDemo.CORREO_DUENO, "no-es-la-contrasena", "10.1.0.1"),
                    intentarIngreso("nadie@cafelaceiba.example", CONTRASENA_DEMO, "10.1.0.2"),
                    intentarIngreso(inactivo.getCorreo(), "contrasena-correcta", "10.1.0.3"),
                    intentarIngreso(deNegocioInactivo.getCorreo(), "contrasena-correcta", "10.1.0.4"));

            for (MvcResult r : respuestas) {
                MockHttpServletResponse respuesta = r.getResponse();
                assertThat(respuesta.getStatus()).isEqualTo(401);
                assertThat(respuesta.getHeader(HttpHeaders.SET_COOKIE)).isNull();
                assertThat(respuesta.getContentAsString())
                        .contains("\"codigo\":\"CREDENCIALES_INVALIDAS\"")
                        .contains("\"detail\":\"Correo o contraseña incorrectos.\"");
            }
        }

        @Test
        @DisplayName("una contraseña de más de 72 bytes no rompe el ingreso: responde 401")
        void contrasenaMuyLarga() throws Exception {
            MvcResult r = intentarIngreso(UsuariosDemo.CORREO_DUENO, "x".repeat(100), "10.1.0.5");
            assertThat(r.getResponse().getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("sin correo responde 400 con el campo")
        void sinCorreo() throws Exception {
            mockMvc.perform(post("/api/auth/ingresar")
                            .contentType("application/json")
                            .content("{\"correo\": \"\", \"contrasena\": \"algo\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                    .andExpect(jsonPath("$.errores[0].campo").value("correo"));
        }
    }

    @Nested
    @DisplayName("GET /api/auth/yo")
    class Yo {

        @Test
        @DisplayName("funciona con la cookie y con Authorization: Bearer")
        void cookieYBearer() throws Exception {
            Cookie sesion = sesionDemo(UsuariosDemo.CORREO_COCINA);

            mockMvc.perform(get("/api/auth/yo").with(con(sesion)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.rol").value("COCINA"));
            mockMvc.perform(get("/api/auth/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + sesion.getValue()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.rol").value("COCINA"));
        }

        @Test
        @DisplayName("sin sesión responde 401 con el cuerpo de error uniforme")
        void sinSesion() throws Exception {
            mockMvc.perform(get("/api/auth/yo"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.title").value("No autenticado"))
                    .andExpect(jsonPath("$.detail").value("Debes iniciar sesión para continuar."))
                    .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                    .andExpect(jsonPath("$.instance").value("/api/auth/yo"))
                    .andExpect(jsonPath("$.marcaTiempo").isNotEmpty());
        }

        @Test
        @DisplayName("un token vencido, de otra clave o de otro emisor responde 401")
        void tokensInvalidos() throws Exception {
            Cookie sesion = sesionDemo(UsuariosDemo.CORREO_DUENO);
            reloj.avanzar(DURACION.plusSeconds(1));
            mockMvc.perform(get("/api/auth/yo").with(con(sesion))).andExpect(status().isUnauthorized());
            reloj.reiniciar();

            byte[] otraClave = new byte[32];
            new SecureRandom().nextBytes(otraClave);
            JwtEncoder ajeno = NimbusJwtEncoder.withSecretKey(new SecretKeySpec(otraClave, "HmacSHA256"))
                    .algorithm(MacAlgorithm.HS256).build();
            String deOtraClave = token(ajeno, "parche");
            String deOtroEmisor = token(encoderDeLaApp, "otro-sistema");

            for (String token : List.of(deOtraClave, deOtroEmisor, "no-es-un-jwt")) {
                mockMvc.perform(get("/api/auth/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
            }
        }

        @Test
        @DisplayName("si desactivan al usuario, su sesión deja de valer de inmediato")
        void usuarioDesactivado() throws Exception {
            Usuario mesero = crearUsuario(Rol.MESERO, "contrasena-de-prueba");
            Cookie sesion = ingresar(mesero.getCorreo(), "contrasena-de-prueba");
            mockMvc.perform(get("/api/auth/yo").with(con(sesion))).andExpect(status().isOk());

            mesero.desactivar();
            usuarios.flush();
            mockMvc.perform(get("/api/auth/yo").with(con(sesion))).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("si le cambian el rol, la sesión usa el rol nuevo sin volver a ingresar")
        void rolCambiado() throws Exception {
            Usuario persona = crearUsuario(Rol.MESERO, "contrasena-de-prueba");
            Cookie sesion = ingresar(persona.getCorreo(), "contrasena-de-prueba");

            persona.cambiarRol(Rol.COCINA);
            usuarios.flush();
            mockMvc.perform(get("/api/auth/yo").with(con(sesion)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.rol").value("COCINA"));
        }

        @Test
        @DisplayName("una cookie vencida no impide ver el menú público")
        void cookieVencidaEnRutaPublica() throws Exception {
            Cookie sesion = sesionDemo(UsuariosDemo.CORREO_MESERO);
            reloj.avanzar(DURACION.plusHours(1));
            mockMvc.perform(get("/api/negocios/{id}/menu", idCafeLaCeiba()).with(con(sesion)))
                    .andExpect(status().isOk());
        }

        private String token(JwtEncoder encoder, String emisor) {
            Instant ahora = Instant.now();
            JwtClaimsSet claims = JwtClaimsSet.builder()
                    .issuer(emisor)
                    .subject("1")
                    .issuedAt(ahora)
                    .expiresAt(ahora.plus(DURACION))
                    .build();
            return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                    .getTokenValue();
        }
    }

    @Nested
    @DisplayName("renovación deslizante")
    class Renovacion {

        @Test
        @DisplayName("antes de la mitad de la vida del token no se renueva")
        void antesDeLaMitad() throws Exception {
            Cookie sesion = sesionDemo(UsuariosDemo.CORREO_MESERO);
            reloj.avanzar(Duration.ofHours(5));

            mockMvc.perform(get("/api/auth/yo").with(con(sesion)))
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        }

        @Test
        @DisplayName("pasada la mitad llega una cookie nueva, y la sesión sigue viva mientras se use")
        void despuesDeLaMitad() throws Exception {
            Cookie original = sesionDemo(UsuariosDemo.CORREO_MESERO);

            reloj.avanzar(Duration.ofHours(7));
            Cookie renovada = mockMvc.perform(get("/api/auth/yo").with(con(original)))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=43200")))
                    .andReturn().getResponse().getCookie(PropiedadesSeguridad.NOMBRE_COOKIE);
            assertThat(renovada.getValue()).isNotEqualTo(original.getValue());

            // A las 13 horas el token original ya venció; el renovado (emitido a las 7) sigue valiendo.
            reloj.avanzar(Duration.ofHours(6));
            mockMvc.perform(get("/api/auth/yo").with(con(original))).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/api/auth/yo").with(con(renovada))).andExpect(status().isOk());
        }

        @Test
        @DisplayName("sin uso durante toda la duración, la sesión vence")
        void venceSinUso() throws Exception {
            Cookie sesion = sesionDemo(UsuariosDemo.CORREO_MESERO);
            reloj.avanzar(DURACION.plusMinutes(1));
            mockMvc.perform(get("/api/auth/yo").with(con(sesion)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        }

        @Test
        @DisplayName("un token enviado como Bearer no se renueva con cookie")
        void bearerNoSeRenueva() throws Exception {
            Cookie sesion = sesionDemo(UsuariosDemo.CORREO_MESERO);
            reloj.avanzar(Duration.ofHours(7));
            mockMvc.perform(get("/api/auth/yo").header(HttpHeaders.AUTHORIZATION, "Bearer " + sesion.getValue()))
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        }
    }

    @Nested
    @DisplayName("POST /api/auth/salir")
    class Salir {

        @Test
        @DisplayName("borra la cookie, con sesión, sin sesión o con la sesión vencida")
        void borraLaCookie() throws Exception {
            Cookie sesion = sesionDemo(UsuariosDemo.CORREO_DUENO);

            salirYVerificar(post("/api/auth/salir").with(con(sesion)));
            salirYVerificar(post("/api/auth/salir"));
            reloj.avanzar(DURACION.plusHours(1));
            salirYVerificar(post("/api/auth/salir").with(con(sesion)));
        }

        private void salirYVerificar(org.springframework.test.web.servlet.RequestBuilder peticion) throws Exception {
            mockMvc.perform(peticion)
                    .andExpect(status().isNoContent())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.allOf(
                            org.hamcrest.Matchers.startsWith(PropiedadesSeguridad.NOMBRE_COOKIE + "=;"),
                            org.hamcrest.Matchers.containsString("Max-Age=0"))));
        }
    }
}
