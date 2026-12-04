package com.sant1sz.parche.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sant1sz.parche.IntegracionTest;
import com.sant1sz.parche.config.UsuariosDemo;
import com.sant1sz.parche.model.Rol;
import com.sant1sz.parche.model.Usuario;
import com.sant1sz.parche.service.CookiesComensal;
import com.sant1sz.parche.service.MesaService;
import com.sant1sz.parche.service.TokensComensal;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** Escanear el QR, entrar como comensal, recuperar el lugar y las mesas vistas por el personal. */
@DisplayName("Sesión de mesa")
class SesionMesaTest extends IntegracionTest {

    @Autowired
    private EntityManager em;

    @Autowired
    private MesaService mesaService;

    /** Tokens fijos de Café La Ceiba (db/demo/R__demo_cafe_la_ceiba.sql). */
    static final String MESA_1 = "hGo0Aj_ObuejR_d4UPJumA";
    static final String MESA_2 = "UNpYxN9KkvxDlc7z9edxJA";

    @Nested
    @DisplayName("entrar a la mesa")
    class Entrar {

        @Test
        @DisplayName("el primero abre la sesión y recibe su token en una cookie httpOnly; en la base solo queda el hash")
        void primeroAbreLaSesion() throws Exception {
            MvcResult r = unirse(MESA_1, "Ana")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("ABIERTA"))
                    .andExpect(jsonPath("$.mesa.numero").value(1))
                    .andExpect(jsonPath("$.negocio.nombre").value("Café La Ceiba"))
                    .andExpect(jsonPath("$.yo.nombre").value("Ana"))
                    .andExpect(jsonPath("$.yo.orden").value(1))
                    .andExpect(jsonPath("$.yo.confirmado").value(false))
                    .andExpect(jsonPath("$.comensales.length()").value(1))
                    .andExpect(jsonPath("$.token").doesNotExist())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.allOf(
                            org.hamcrest.Matchers.startsWith(CookiesComensal.NOMBRE + "="),
                            org.hamcrest.Matchers.containsString("HttpOnly"),
                            org.hamcrest.Matchers.containsString("SameSite=Lax"),
                            org.hamcrest.Matchers.containsString("Max-Age=43200"))))
                    .andReturn();

            String token = r.getResponse().getCookie(CookiesComensal.NOMBRE).getValue();
            Long id = ((Number) JsonPath.read(r.getResponse().getContentAsString(), "$.yo.id")).longValue();
            assertThat(jdbc.queryForObject("select token_hash from comensal where id = ?", String.class, id))
                    .isEqualTo(TokensComensal.hash(token))
                    .isNotEqualTo(token);
        }

        @Test
        @DisplayName("los siguientes se unen a la misma sesión, en orden de llegada")
        void otrosSeUnen() throws Exception {
            long sesion = idSesion(unirse(MESA_1, "Ana").andReturn());
            MvcResult beto = unirse(MESA_1, "Beto")
                    .andExpect(jsonPath("$.yo.orden").value(2))
                    .andExpect(jsonPath("$.comensales[*].nombre").value(org.hamcrest.Matchers.contains("Ana", "Beto")))
                    .andReturn();
            assertThat(idSesion(beto)).isEqualTo(sesion);
        }

        @Test
        @DisplayName("el nombre se limpia de espacios, empieza con mayúscula si vino en minúscula y se valida")
        void nombre() throws Exception {
            unirse(MESA_1, "  Ana    María  ").andExpect(jsonPath("$.yo.nombre").value("Ana María"));
            unirse(MESA_1, "maría josé").andExpect(jsonPath("$.yo.nombre").value("María José"));
            unirse(MESA_1, "DJ").andExpect(jsonPath("$.yo.nombre").value("DJ"));
            // El límite de 40 se mide ya limpio: con espacios alrededor sigue siendo válido.
            unirse(MESA_1, "Beto" + " ".repeat(40)).andExpect(status().isOk()).andExpect(jsonPath("$.yo.nombre").value("Beto"));
            for (String invalido : List.of("", "   ", "　　", "x".repeat(41))) {
                unirse(MESA_1, invalido)
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                        .andExpect(jsonPath("$.errores[0].campo").value("nombre"));
            }
        }

        @Test
        @DisplayName("una mesa que no existe responde 404")
        void mesaInexistente() throws Exception {
            unirse("MesaQueNoExiste123", "Ana")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.codigo").value("RECURSO_NO_ENCONTRADO"));
        }

        @Test
        @DisplayName("una mesa admite hasta 20 personas; los retirados no cuentan")
        void maximoDeComensales() throws Exception {
            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
            MvcResult primero = unirse(MESA_1, "Persona 1").andReturn();
            long sesion = idSesion(primero);
            Long[] primeros = new Long[MesaService.MAXIMO_POR_CONFIRMAR];
            primeros[0] = idYo(primero);
            for (int i = 2; i <= MesaService.MAXIMO_POR_CONFIRMAR; i++) {
                primeros[i - 1] = idYo(unirse(MESA_1, "Persona " + i).andExpect(status().isOk()).andReturn());
            }
            pedirConfirmacion(mesero, sesion, primeros).andExpect(status().isOk());
            Long ultimo = null;
            for (int i = MesaService.MAXIMO_POR_CONFIRMAR + 1; i <= MesaService.MAXIMO_COMENSALES; i++) {
                ultimo = idYo(unirse(MESA_1, "Persona " + i).andExpect(status().isOk()).andReturn());
            }
            unirse(MESA_1, "Una más")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("MESA_LLENA"));

            // Se quita a alguien por confirmar: así queda lugar en los 20 y también entre los 10 pendientes.
            pedirRetiro(mesero, sesion, ultimo).andExpect(status().isOk());
            unirse(MESA_1, "Una más").andExpect(status().isOk()).andExpect(jsonPath("$.yo.orden").value(21));
        }

        @Test
        @DisplayName("como mucho 10 personas pueden esperar confirmación a la vez: una foto del QR no llena la mesa")
        void maximoPorConfirmar() throws Exception {
            for (int i = 1; i <= MesaService.MAXIMO_POR_CONFIRMAR; i++) {
                unirse(MESA_1, "Desconocido " + i).andExpect(status().isOk());
            }
            unirse(MESA_1, "Uno más")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("MESA_POR_CONFIRMAR"));
        }

        @Test
        @DisplayName("el endpoint público de la mesa no muestra quién está en ella")
        void noFiltraNombres() throws Exception {
            unirse(MESA_1, "Valentina").andExpect(status().isOk());
            String cuerpo = mockMvc.perform(get("/api/mesas/{token}", MESA_1))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(cuerpo).doesNotContain("Valentina");
        }

        @Test
        @DisplayName("con la cuenta pedida se puede entrar a la mesa, y el endpoint público lo indica")
        void cuentaPedida() throws Exception {
            long sesion = idSesion(unirse(MESA_1, "Ana").andReturn());
            jdbc.update("update sesion_mesa set estado = 'CUENTA_PEDIDA', cuenta_pedida_en = now() where id = ?", sesion);
            em.clear(); // el cambio fue por SQL: que JPA no siga usando la sesión que ya tenía cargada

            mockMvc.perform(get("/api/mesas/{token}", MESA_1)).andExpect(jsonPath("$.cuentaPedida").value(true));
            MvcResult tarde = unirse(MESA_1, "Llegó tarde").andExpect(jsonPath("$.estado").value("CUENTA_PEDIDA")).andReturn();
            assertThat(idSesion(tarde)).isEqualTo(sesion);
        }
    }

    @Nested
    @DisplayName("recuperar el lugar")
    class Recuperar {

        @Test
        @DisplayName("con la cookie, la persona vuelve a su lugar sin dar el nombre otra vez")
        void conLaCookie() throws Exception {
            MvcResult ana = unirse(MESA_1, "Ana").andReturn();
            Cookie cookie = cookieDe(ana);

            mockMvc.perform(get("/api/comensal/yo").with(con(cookie)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.yo.nombre").value("Ana"))
                    .andExpect(jsonPath("$.idSesion").value(idSesion(ana)));
        }

        @Test
        @DisplayName("sin cookie o con un token falso responde 401 con un mensaje neutro")
        void sinCookieOFalsa() throws Exception {
            mockMvc.perform(get("/api/comensal/yo"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("COMENSAL_SIN_SESION"))
                    .andExpect(jsonPath("$.detail").value("Escanea el código de tu mesa para entrar."));
            mockMvc.perform(get("/api/comensal/yo").with(con(new Cookie(CookiesComensal.NOMBRE, TokensComensal.generar()))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("COMENSAL_SIN_SESION"));
        }

        @Test
        @DisplayName("salir borra la cookie en este navegador")
        void salir() throws Exception {
            mockMvc.perform(post("/api/comensal/salir"))
                    .andExpect(status().isNoContent())
                    .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.allOf(
                            org.hamcrest.Matchers.startsWith(CookiesComensal.NOMBRE + "=;"),
                            org.hamcrest.Matchers.containsString("Max-Age=0"))));
        }
    }

    @Nested
    @DisplayName("sesiones abandonadas")
    class Abandonadas {

        @Test
        @DisplayName("sin confirmar y 30 minutos sin actividad: se cierra sola al escanear y se abre otra")
        void sinConfirmar() throws Exception {
            MvcResult ana = unirse(MESA_1, "Ana").andReturn();
            long vieja = idSesion(ana);

            reloj.avanzar(Duration.ofMinutes(29));
            assertThat(idSesion(unirse(MESA_1, "Beto").andReturn())).as("a los 29 minutos sigue").isEqualTo(vieja);

            // El ingreso de Beto (sin confirmar) no extiende la sesión: a los 30 minutos de abierta, termina.
            reloj.avanzar(Duration.ofMinutes(1));
            mockMvc.perform(get("/api/comensal/yo").with(con(cookieDe(ana))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("MESA_INACTIVA"))
                    .andExpect(jsonPath("$.detail").value(
                            "Esta mesa estuvo mucho tiempo sin actividad. Vuelve a escanear el código para entrar."));
            long nueva = idSesion(unirse(MESA_1, "Caro").andExpect(jsonPath("$.yo.orden").value(1)).andReturn());

            assertThat(nueva).isNotEqualTo(vieja);
            assertThat(jdbc.queryForMap("select estado, motivo_cierre, cerrada_por from sesion_mesa where id = ?", vieja))
                    .containsEntry("estado", "CERRADA")
                    .containsEntry("motivo_cierre", "INACTIVIDAD")
                    .containsEntry("cerrada_por", null);
        }

        @Test
        @DisplayName("con alguien confirmado y 3 horas sin actividad: se cierra sola al escanear y se abre otra")
        void confirmada() throws Exception {
            MvcResult ana = unirse(MESA_1, "Ana").andReturn();
            long vieja = idSesion(ana);
            pedirConfirmacion(sesionDemo(UsuariosDemo.CORREO_MESERO), vieja, idYo(ana)).andExpect(status().isOk());

            reloj.avanzar(Duration.ofMinutes(179));
            mockMvc.perform(get("/api/comensal/yo").with(con(cookieDe(ana)))).andExpect(status().isOk());

            reloj.avanzar(Duration.ofMinutes(1));
            mockMvc.perform(get("/api/comensal/yo").with(con(cookieDe(ana))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("MESA_INACTIVA"));
            long nueva = idSesion(unirse(MESA_1, "Siguiente grupo").andReturn());

            assertThat(nueva).isNotEqualTo(vieja);
            assertThat(jdbc.queryForObject("select motivo_cierre from sesion_mesa where id = ?", String.class, vieja))
                    .isEqualTo("INACTIVIDAD");
        }

        @Test
        @DisplayName("quien entra no cuenta como actividad (así no borra la marca \"revisar\"); cuando el mesero lo confirma, sí")
        void ingresoNoEsActividad() throws Exception {
            MvcResult ana = unirse(MESA_1, "Ana").andReturn();
            long sesion = idSesion(ana);
            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
            pedirConfirmacion(mesero, sesion, idYo(ana));
            reloj.avanzar(Duration.ofMinutes(170));
            MvcResult beto = unirse(MESA_1, "Beto").andReturn();
            mockMvc.perform(get("/api/personal/mesas").with(con(mesero)))
                    .andExpect(jsonPath("$[?(@.idSesion == %d)].revisar".formatted(sesion)).value(org.hamcrest.Matchers.contains(true)));
            pedirConfirmacion(mesero, sesion, idYo(beto)).andExpect(status().isOk());
            reloj.avanzar(Duration.ofMinutes(20));
            assertThat(idSesion(unirse(MESA_1, "Caro").andReturn()))
                    .as("3 h 10 min desde que se confirmó a Ana, pero solo 20 min desde que se confirmó a Beto")
                    .isEqualTo(sesion);
        }

        @Test
        @DisplayName("ingresos sin confirmar repetidos no mantienen viva una sesión que nadie confirmó")
        void ingresosSinConfirmarNoExtienden() throws Exception {
            long sesion = idSesion(unirse(MESA_1, "Desconocido 1").andReturn());
            for (int i = 2; i <= 4; i++) {
                reloj.avanzar(Duration.ofMinutes(9));
                unirse(MESA_1, "Desconocido " + i);
            }
            reloj.avanzar(Duration.ofMinutes(4)); // 31 minutos desde que se abrió
            assertThat(idSesion(unirse(MESA_1, "Grupo real").andReturn())).isNotEqualTo(sesion);
        }

        @Test
        @DisplayName("con plata pendiente nunca se cierra sola: a las 4 horas la persona sigue, el mesero la ve y el escaneo cae en la misma sesión")
        void conPendientesNoSeCierra() throws Exception {
            MvcResult ana = unirse(MESA_1, "Ana").andReturn();
            long sesion = idSesion(ana);
            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
            pedirConfirmacion(mesero, sesion, idYo(ana)).andExpect(status().isOk());
            // Un pedido sin entregar y sin pagar: lo de la persona del portátil que pidió y se quedó trabajando.
            pedirUnTinto(cookieDe(ana));

            reloj.avanzar(Duration.ofHours(4));

            // Sus peticiones siguen valiendo, y el latido no le corta la conexión.
            mockMvc.perform(get("/api/comensal/yo").with(con(cookieDe(ana)))).andExpect(status().isOk());
            assertThat(mesaService.lugaresVigentes(List.of(idYo(ana)))).containsExactly(idYo(ana));
            // El mesero la ve, marcada para revisar, y puede trabajar en ella.
            mockMvc.perform(get("/api/personal/mesas").with(con(mesero)))
                    .andExpect(jsonPath("$[?(@.idSesion == %d)].revisar".formatted(sesion)).value(org.hamcrest.Matchers.contains(true)));
            // Quien escanea entra a la misma sesión: el consumo sin pagar no queda en una sesión que nadie ve.
            MvcResult beto = unirse(MESA_1, "Beto").andExpect(status().isOk()).andReturn();
            assertThat(idSesion(beto)).isEqualTo(sesion);
            // Al confirmarla, el mesero ve los pendientes de antes; "Es el mismo grupo" la confirma.
            pedirConfirmacion(mesero, sesion, idYo(beto)).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PENDIENTES_DE_ANTES"));
            mockMvc.perform(post("/api/personal/sesiones/{id}/confirmar", sesion).with(con(mesero))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"comensales\": [%d], \"revisado\": true}".formatted(idYo(beto))))
                    .andExpect(status().isOk());
            assertThat(jdbc.queryForObject("select estado from sesion_mesa where id = ?", String.class, sesion)).isEqualTo("ABIERTA");
        }

        @Test
        @DisplayName("sin pendientes (entregado y pagado), a las 3 horas se cierra sola como siempre")
        void sinPendientesSeCierra() throws Exception {
            MvcResult ana = unirse(MESA_1, "Ana").andReturn();
            long sesion = idSesion(ana);
            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
            pedirConfirmacion(mesero, sesion, idYo(ana)).andExpect(status().isOk());
            long pedido = pedirUnTinto(cookieDe(ana));
            Cookie cocina = sesionDemo(UsuariosDemo.CORREO_COCINA);
            mockMvc.perform(post("/api/cocina/pedidos/{id}/listo", pedido).with(con(cocina))).andExpect(status().isOk());
            mockMvc.perform(post("/api/personal/pedidos/{id}/entregado", pedido).with(con(mesero))).andExpect(status().isOk());
            mockMvc.perform(post("/api/personal/sesiones/{id}/pagos", sesion).with(con(mesero))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"comensales\": [%d], \"montoVisto\": %d, \"propina\": 0, \"metodo\": \"EFECTIVO\"}"
                                    .formatted(idYo(ana), precioDelTinto())))
                    .andExpect(status().isOk());

            reloj.avanzar(Duration.ofHours(3));

            mockMvc.perform(get("/api/comensal/yo").with(con(cookieDe(ana))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("MESA_INACTIVA"));
            assertThat(mesaService.lugaresVigentes(List.of(idYo(ana)))).isEmpty();
            mockMvc.perform(get("/api/personal/mesas").with(con(mesero)))
                    .andExpect(jsonPath("$[?(@.idSesion == %d)]".formatted(sesion)).isEmpty());
            assertThat(idSesion(unirse(MESA_1, "Siguiente grupo").andReturn())).isNotEqualTo(sesion);
            assertThat(jdbc.queryForObject("select motivo_cierre from sesion_mesa where id = ?", String.class, sesion))
                    .isEqualTo("INACTIVIDAD");
        }

        @Test
        @DisplayName("un pedido pagado que nadie marcó como entregado no la deja abierta: a las 3 horas se cierra sola")
        void pagadoSinEntregarSeCierra() throws Exception {
            MvcResult ana = unirse(MESA_1, "Ana").andReturn();
            long sesion = idSesion(ana);
            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
            pedirConfirmacion(mesero, sesion, idYo(ana)).andExpect(status().isOk());
            pedirUnTinto(cookieDe(ana));
            mockMvc.perform(post("/api/personal/sesiones/{id}/pagos", sesion).with(con(mesero))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"comensales\": [%d], \"montoVisto\": %d, \"propina\": 0, \"metodo\": \"EFECTIVO\"}"
                                    .formatted(idYo(ana), precioDelTinto())))
                    .andExpect(status().isOk());

            // Para el mesero, al cerrar, sigue siendo un pendiente.
            pedirCierre(mesero, sesion)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.pedidosSinEntregar").value(1));

            reloj.avanzar(Duration.ofHours(3));
            mockMvc.perform(get("/api/comensal/yo").with(con(cookieDe(ana))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("MESA_INACTIVA"));
            assertThat(idSesion(unirse(MESA_1, "Siguiente grupo").andReturn())).isNotEqualTo(sesion);
        }

        @Test
        @DisplayName("el mesero no ve las sesiones abandonadas, y no puede confirmar en ellas")
        void meseroNoVeAbandonadas() throws Exception {
            MvcResult ana = unirse(MESA_2, "Ana").andReturn();
            long sesion = idSesion(ana);
            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);

            reloj.avanzar(Duration.ofMinutes(31));
            mockMvc.perform(get("/api/personal/mesas").with(con(mesero)))
                    .andExpect(jsonPath("$[?(@.idSesion == %d)]".formatted(sesion)).isEmpty());
            pedirConfirmacion(mesero, sesion, idYo(ana))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("MESA_CERRADA"));
        }
    }

    @Nested
    @DisplayName("el personal")
    class Personal {

        @Test
        @DisplayName("ve las mesas abiertas de su negocio con sus comensales; la cocina no puede")
        void listar() throws Exception {
            long sesion = idSesion(unirse(MESA_2, "Ana").andReturn());
            unirse(MESA_2, "Beto");

            mockMvc.perform(get("/api/personal/mesas").with(con(sesionDemo(UsuariosDemo.CORREO_MESERO))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.idSesion == %d)].numeroMesa".formatted(sesion)).value(org.hamcrest.Matchers.contains(2)))
                    .andExpect(jsonPath("$[?(@.idSesion == %d)].porConfirmar".formatted(sesion)).value(org.hamcrest.Matchers.contains(2)))
                    .andExpect(jsonPath("$[?(@.idSesion == %d)].revisar".formatted(sesion)).value(org.hamcrest.Matchers.contains(false)));

            mockMvc.perform(get("/api/personal/mesas").with(con(sesionDemo(UsuariosDemo.CORREO_COCINA))))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/personal/mesas").with(con(sesionDeOtroNegocio())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        @DisplayName("una mesa con más de 2 horas sin actividad queda marcada para revisar")
        void marcaParaRevisar() throws Exception {
            MvcResult ana = unirse(MESA_2, "Ana").andReturn();
            long sesion = idSesion(ana);
            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
            pedirConfirmacion(mesero, sesion, idYo(ana));

            reloj.avanzar(Duration.ofMinutes(121));
            mockMvc.perform(get("/api/personal/mesas").with(con(mesero)))
                    .andExpect(jsonPath("$[?(@.idSesion == %d)].revisar".formatted(sesion)).value(org.hamcrest.Matchers.contains(true)));
        }

        @Test
        @DisplayName("confirmar solo afecta a quienes el mesero tenía en pantalla; quien llega después queda por confirmar")
        void confirmar() throws Exception {
            MvcResult ana = unirse(MESA_1, "Ana").andReturn();
            long sesion = idSesion(ana);
            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);

            pedirConfirmacion(mesero, sesion, idYo(ana))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.porConfirmar").value(0))
                    .andExpect(jsonPath("$.comensales[0].confirmado").value(true));
            mockMvc.perform(get("/api/comensal/yo").with(con(cookieDe(ana)))).andExpect(jsonPath("$.yo.confirmado").value(true));

            MvcResult tarde = unirse(MESA_1, "Llegó tarde").andReturn();
            mockMvc.perform(get("/api/comensal/yo").with(con(cookieDe(tarde))))
                    .andExpect(jsonPath("$.yo.confirmado").value(false));
        }

        @Test
        @DisplayName("confirmar valida la lista: otra mesa 404, alguien retirado 409, lista vacía 400")
        void confirmarValida() throws Exception {
            MvcResult ana = unirse(MESA_1, "Ana").andReturn();
            MvcResult beto = unirse(MESA_1, "Beto").andReturn();
            MvcResult deOtraMesa = unirse(MESA_2, "Caro").andReturn();
            long sesion = idSesion(ana);
            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);

            pedirConfirmacion(mesero, sesion, idYo(deOtraMesa)).andExpect(status().isNotFound());
            pedirRetiro(mesero, sesion, idYo(beto)).andExpect(status().isOk());
            pedirConfirmacion(mesero, sesion, idYo(ana), idYo(beto))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("LISTA_DESACTUALIZADA"));
            pedirConfirmacion(mesero, sesion).andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("quitar a alguien invalida su cookie de inmediato, con un mensaje neutro")
        void retirar() throws Exception {
            MvcResult ana = unirse(MESA_1, "Ana").andReturn();
            MvcResult intruso = unirse(MESA_1, "Intruso").andReturn();
            long sesion = idSesion(ana);

            pedirRetiro(sesionDemo(UsuariosDemo.CORREO_DUENO), sesion, idYo(intruso))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.comensales[*].nombre").value(org.hamcrest.Matchers.contains("Ana")));

            mockMvc.perform(get("/api/comensal/yo").with(con(cookieDe(intruso))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("COMENSAL_SIN_SESION"))
                    .andExpect(jsonPath("$.detail").value("Ya no estás en esta mesa. Si sigues aquí, vuelve a escanear el código."));
            mockMvc.perform(get("/api/comensal/yo").with(con(cookieDe(ana))))
                    .andExpect(jsonPath("$.comensales[*].nombre").value(org.hamcrest.Matchers.contains("Ana")));

            // Si vuelve a escanear, entra como alguien nuevo, por confirmar.
            unirse(MESA_1, "Intruso").andExpect(jsonPath("$.yo.confirmado").value(false)).andExpect(jsonPath("$.yo.orden").value(3));
        }

        @Test
        @DisplayName("cerrar la mesa invalida a sus comensales; el siguiente que escanea abre una sesión nueva")
        void cerrar() throws Exception {
            MvcResult ana = unirse(MESA_1, "Ana").andReturn();
            long sesion = idSesion(ana);
            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);

            pedirCierre(mesero, sesion).andExpect(status().isNoContent());
            pedirCierre(mesero, sesion).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("MESA_CERRADA"));

            mockMvc.perform(get("/api/comensal/yo").with(con(cookieDe(ana))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("MESA_CERRADA"))
                    .andExpect(jsonPath("$.detail").value("Esta mesa ya se cerró. ¡Gracias por venir!"));
            assertThat(jdbc.queryForObject("select motivo_cierre from sesion_mesa where id = ?", String.class, sesion))
                    .isEqualTo("MESERO");
            assertThat(idSesion(unirse(MESA_1, "Siguiente").andReturn())).isNotEqualTo(sesion);
        }

        @Test
        @DisplayName("el personal de otro negocio no puede confirmar, retirar ni cerrar: la mesa no existe para él")
        void otroNegocio() throws Exception {
            MvcResult ana = unirse(MESA_1, "Ana").andReturn();
            long sesion = idSesion(ana);
            Cookie ajeno = sesionDeOtroNegocio();

            pedirConfirmacion(ajeno, sesion, idYo(ana)).andExpect(status().isNotFound());
            pedirRetiro(ajeno, sesion, idYo(ana)).andExpect(status().isNotFound());
            pedirCierre(ajeno, sesion).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/comensal/yo").with(con(cookieDe(ana)))).andExpect(jsonPath("$.yo.confirmado").value(false));
        }

        @Test
        @DisplayName("la cocina no confirma, no retira ni cierra mesas")
        void cocinaNo() throws Exception {
            MvcResult ana = unirse(MESA_1, "Ana").andReturn();
            Cookie cocina = sesionDemo(UsuariosDemo.CORREO_COCINA);
            pedirConfirmacion(cocina, idSesion(ana), idYo(ana)).andExpect(status().isForbidden());
            pedirCierre(cocina, idSesion(ana)).andExpect(status().isForbidden());
        }

        private Cookie sesionDeOtroNegocio() throws Exception {
            Usuario ajeno = crearUsuario(Rol.MESERO, "contrasena-de-prueba");
            return ingresar(ajeno.getCorreo(), "contrasena-de-prueba");
        }
    }

    // ---------------------------------------------------------------------------------------------

    private ResultActions unirse(String tokenMesa, String nombre) throws Exception {
        return mockMvc.perform(post("/api/mesas/{token}/comensales", tokenMesa)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\": \"" + nombre.replace("\"", "\\\"") + "\"}"));
    }

    private ResultActions pedirConfirmacion(Cookie personal, long sesion, Long... comensales) throws Exception {
        String lista = String.join(", ", java.util.Arrays.stream(comensales).map(String::valueOf).toList());
        return mockMvc.perform(post("/api/personal/sesiones/{id}/confirmar", sesion)
                .with(con(personal))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"comensales\": [" + lista + "]}"));
    }

    private ResultActions pedirRetiro(Cookie personal, long sesion, long comensal) throws Exception {
        // En estas pruebas nadie pidió ni eligió nada: el mesero vio $0 y si estaba confirmado.
        Boolean confirmado = jdbc.queryForObject("select confirmado_en is not null from comensal where id = ?", Boolean.class, comensal);
        return mockMvc.perform(post("/api/personal/sesiones/{id}/comensales/{comensal}/retirar", sesion, comensal)
                .with(con(personal))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"totalPedido\": 0, \"totalCarrito\": 0, \"confirmado\": " + confirmado + "}"));
    }

    private ResultActions pedirCierre(Cookie personal, long sesion) throws Exception {
        return mockMvc.perform(post("/api/personal/sesiones/{id}/cerrar", sesion).with(con(personal)));
    }

    /** Agrega un tinto al carrito y lo pide; devuelve el id del pedido. */
    private long pedirUnTinto(Cookie comensal) throws Exception {
        mockMvc.perform(post("/api/comensal/carrito").with(con(comensal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idProducto\": %d, \"cantidad\": 1}".formatted(idDelTinto())))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/comensal/pedidos").with(con(comensal))).andExpect(status().isOk());
        return jdbc.queryForObject("select max(id) from pedido where id_negocio = ?", Long.class, idCafeLaCeiba());
    }

    private long idDelTinto() {
        return jdbc.queryForObject("select id from producto where nombre = 'Tinto' and id_negocio = ?", Long.class, idCafeLaCeiba());
    }

    private long precioDelTinto() {
        return jdbc.queryForObject("select precio from producto where id = ?", Long.class, idDelTinto());
    }

    private static Cookie cookieDe(MvcResult ingreso) {
        return ingreso.getResponse().getCookie(CookiesComensal.NOMBRE);
    }

    private static long idSesion(MvcResult r) throws Exception {
        return ((Number) JsonPath.read(r.getResponse().getContentAsString(), "$.idSesion")).longValue();
    }

    private static Long idYo(MvcResult r) throws Exception {
        return ((Number) JsonPath.read(r.getResponse().getContentAsString(), "$.yo.id")).longValue();
    }
}
