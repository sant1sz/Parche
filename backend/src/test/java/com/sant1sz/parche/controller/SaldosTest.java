package com.sant1sz.parche.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sant1sz.parche.IntegracionTest;
import com.sant1sz.parche.config.UsuariosDemo;
import com.sant1sz.parche.model.Rol;
import com.sant1sz.parche.model.Usuario;
import com.sant1sz.parche.service.CookiesComensal;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("Pendientes de antes, saldos pendientes y dar por perdido")
class SaldosTest extends IntegracionTest {

    private static final String MESA_1 = "hGo0Aj_ObuejR_d4UPJumA";
    /** Precios de la demo (db/demo/R__demo_cafe_la_ceiba.sql). */
    private static final long CALENTADO = 18_000;
    private static final long TINTO = 3_500;
    /** Más de las 2 horas sin actividad que marcan una mesa para revisar, y menos de las 3 del abandono. */
    private static final Duration QUIETA = Duration.ofHours(2).plusMinutes(5);

    @Autowired
    private EntityManager em;

    private Cookie mesero;
    private Cookie dueno;
    private long calentado;
    private long tinto;

    @BeforeEach
    void preparar() throws Exception {
        mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
        dueno = sesionDemo(UsuariosDemo.CORREO_DUENO);
        calentado = producto("Calentado paisa");
        tinto = producto("Tinto");
    }

    @Nested
    @DisplayName("pendientes de antes")
    class PendientesDeAntes {

        @Test
        @DisplayName("al confirmar en una mesa quieta con pendientes responde la lista; \"es el mismo grupo\" confirma")
        void alConfirmar() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana, false).andExpect(status().isOk());
            pedir(ana, calentado);
            reloj.avanzar(QUIETA);

            Comensal beto = entrar("Beto");
            assertThat(beto.sesion()).isEqualTo(ana.sesion());
            confirmar(beto, false).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PENDIENTES_DE_ANTES"))
                    .andExpect(jsonPath("$.detail").value("La mesa 1 tiene pendientes de antes. Revísala antes de seguir."))
                    .andExpect(jsonPath("$.idSesion").value(ana.sesion()))
                    .andExpect(jsonPath("$.sinPagar[0].nombre").value("Ana"))
                    .andExpect(jsonPath("$.sinPagar[0].monto").value(CALENTADO))
                    .andExpect(jsonPath("$.pagosPorConfirmar").value(0))
                    .andExpect(jsonPath("$.pedidosSinEntregar").value(1));
            assertThat(confirmado(beto)).isFalse();

            confirmar(beto, true).andExpect(status().isOk());
            assertThat(confirmado(beto)).isTrue();
        }

        @Test
        @DisplayName("sin pendientes, o con actividad reciente, se confirma como siempre")
        void sinPendientes() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana, false).andExpect(status().isOk());
            pedir(ana, tinto);
            // Con actividad reciente no se revisa, aunque haya pendientes.
            Comensal beto = entrar("Beto");
            confirmar(beto, false).andExpect(status().isOk());
            registrarPago(ana.sesion(), TINTO, ana.id()).andExpect(status().isOk());
            entregarTodo(ana.sesion());

            reloj.avanzar(QUIETA);
            Comensal caro = entrar("Caro");
            confirmar(caro, false).andExpect(status().isOk());
        }

        @Test
        @DisplayName("\"es un grupo nuevo\": se cierra la anterior y quien escanea cae en una sesión limpia")
        void grupoNuevo() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana, false).andExpect(status().isOk());
            pedir(ana, calentado);
            reloj.avanzar(QUIETA);
            Comensal beto = entrar("Beto");
            confirmar(beto, false).andExpect(status().isConflict());

            cerrar(ana.sesion()).andExpect(status().isNoContent());
            Comensal betoOtraVez = entrar("Beto");
            assertThat(betoOtraVez.sesion()).isNotEqualTo(ana.sesion());
            confirmar(betoOtraVez, false).andExpect(status().isOk());
            saldos(mesero).andExpect(jsonPath("$[0].idSesion").value(ana.sesion()));
        }

        @Test
        @DisplayName("en \"Abrir mesa\" se marca, y abrirla responde la lista en vez de \"ocupada\"")
        void alAbrir() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana, false).andExpect(status().isOk());
            pedir(ana, calentado);
            Comensal caro = entrarEn(tokenDeMesa(2), "Caro");
            confirmar(caro, false).andExpect(status().isOk());

            mesasDelLocal().andExpect(jsonPath("$[0].libre").value(false))
                    .andExpect(jsonPath("$[0].idSesion").value(ana.sesion()))
                    .andExpect(jsonPath("$[0].pendientesDeAntes").value(false))
                    .andExpect(jsonPath("$[2].idSesion").doesNotExist());
            abrir(1).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("MESA_OCUPADA"));

            reloj.avanzar(QUIETA);
            mesasDelLocal().andExpect(jsonPath("$[0].pendientesDeAntes").value(true))
                    // La mesa 2 está quieta pero sin pendientes.
                    .andExpect(jsonPath("$[1].pendientesDeAntes").value(false));
            abrir(1).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PENDIENTES_DE_ANTES"))
                    .andExpect(jsonPath("$.idSesion").value(ana.sesion()));
            abrir(2).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("MESA_OCUPADA"));

            // "Es un grupo nuevo: cerrar la anterior y abrirla".
            cerrar(ana.sesion()).andExpect(status().isNoContent());
            abrir(1).andExpect(status().isOk());
        }
    }

    @Nested
    @DisplayName("saldos pendientes")
    class Saldos {

        @Test
        @DisplayName("una mesa cerrada con consumo sin pagar aparece, con su cuenta; cobrada con \"Registrar pago\", sale")
        void cobrarDespues() throws Exception {
            Comensal ana = entrar("Ana");
            Comensal beto = entrar("Beto");
            confirmar(ana, false).andExpect(status().isOk());
            confirmar(beto, false).andExpect(status().isOk());
            pedir(ana, calentado);
            pedir(beto, tinto);
            registrarPago(ana.sesion(), TINTO, beto.id()).andExpect(status().isOk());
            cerrar(ana.sesion()).andExpect(status().isNoContent());

            saldos(mesero).andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].idSesion").value(ana.sesion()))
                    .andExpect(jsonPath("$[0].numeroMesa").value(1))
                    .andExpect(jsonPath("$[0].cerradaEn").isNotEmpty())
                    .andExpect(jsonPath("$[0].cuenta.pendiente").value(CALENTADO))
                    .andExpect(jsonPath("$[0].cuenta.partes[*].estado").value(contains("SIN_PAGAR", "PAGADO")));

            // La mesa cerrada ya no está en la lista de mesas abiertas, pero se cobra igual.
            registrarPago(ana.sesion(), CALENTADO, ana.id()).andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("CERRADA"))
                    .andExpect(jsonPath("$.cuenta.pagada").value(true));
            saldos(mesero).andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        @DisplayName("un pago por confirmar cuenta como saldo hasta que se confirma")
        void porConfirmar() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana, false).andExpect(status().isOk());
            pedir(ana, tinto);
            mockMvc.perform(post("/api/comensal/pagos").with(con(ana.cookie())).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"comensales\": [%d], \"montoVisto\": %d, \"propina\": 0, \"metodo\": \"BREB\"}".formatted(ana.id(), TINTO)))
                    .andExpect(status().isOk());
            cerrar(ana.sesion()).andExpect(status().isNoContent());

            MvcResult r = saldos(mesero).andExpect(jsonPath("$[0].cuenta.porConfirmar").value(TINTO)).andReturn();
            long idPago = ((Number) JsonPath.read(r.getResponse().getContentAsString(), "$[0].cuenta.pagos[0].id")).longValue();
            mockMvc.perform(post("/api/personal/pagos/{id}/confirmar", idPago).with(con(mesero))).andExpect(status().isOk());
            saldos(mesero).andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        @DisplayName("no aparecen: una mesa abierta, una cerrada sin saldo, una de hace más de 30 días ni una de otro negocio")
        void quienNoAparece() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana, false).andExpect(status().isOk());
            pedir(ana, tinto);
            saldos(mesero).andExpect(jsonPath("$", hasSize(0)));

            registrarPago(ana.sesion(), TINTO, ana.id()).andExpect(status().isOk());
            cerrar(ana.sesion()).andExpect(status().isNoContent());
            saldos(mesero).andExpect(jsonPath("$", hasSize(0)));

            Comensal beto = entrar("Beto");
            confirmar(beto, false).andExpect(status().isOk());
            pedir(beto, tinto);
            cerrar(beto.sesion()).andExpect(status().isNoContent());
            saldos(mesero).andExpect(jsonPath("$", hasSize(1)));
            saldos(dueno).andExpect(jsonPath("$", hasSize(1)));

            Usuario otro = crearUsuario(Rol.MESERO, "otra-clave-larga");
            saldos(ingresar(otro.getCorreo(), "otra-clave-larga")).andExpect(jsonPath("$", hasSize(0)));
            mockMvc.perform(get("/api/personal/saldos").with(con(sesionDemo(UsuariosDemo.CORREO_COCINA))))
                    .andExpect(status().isForbidden());

            reloj.avanzar(Duration.ofDays(31));
            saldos(ingresar(UsuariosDemo.CORREO_MESERO, CONTRASENA_DEMO)).andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        @DisplayName("un mesero de otro negocio no cobra un saldo ajeno")
        void aislamiento() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana, false).andExpect(status().isOk());
            pedir(ana, tinto);
            cerrar(ana.sesion()).andExpect(status().isNoContent());
            Usuario otro = crearUsuario(Rol.MESERO, "otra-clave-larga");
            mockMvc.perform(post("/api/personal/sesiones/{id}/pagos", ana.sesion()).with(con(ingresar(otro.getCorreo(), "otra-clave-larga")))
                            .contentType(MediaType.APPLICATION_JSON).content(cuerpoPago(TINTO, ana.id())))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("dar por perdido")
    class DarPorPerdido {

        @Test
        @DisplayName("solo el dueño: el mesero recibe 403")
        void soloElDueno() throws Exception {
            Comensal ana = sesionCerradaConSaldo();
            perdido(mesero, ana.sesion(), CALENTADO).andExpect(status().isForbidden());
            perdido(sesionDemo(UsuariosDemo.CORREO_COCINA), ana.sesion(), CALENTADO).andExpect(status().isForbidden());
            saldos(mesero).andExpect(jsonPath("$", hasSize(1)));
            em.flush();
            assertThat(jdbc.queryForObject("select saldo_perdido_en from sesion_mesa where id = ?", Object.class, ana.sesion())).isNull();
        }

        @Test
        @DisplayName("el dueño lo da por perdido: queda quién, cuándo y cuánto, y sale de la lista")
        void elDueno() throws Exception {
            Comensal ana = sesionCerradaConSaldo();
            perdido(dueno, ana.sesion(), CALENTADO - 1).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("CUENTA_DESACTUALIZADA"));

            perdido(dueno, ana.sesion(), CALENTADO).andExpect(status().isNoContent());
            em.flush();
            Map<String, Object> fila = jdbc.queryForMap(
                    "select saldo_perdido_en, saldo_perdido_por, saldo_perdido_monto from sesion_mesa where id = ?", ana.sesion());
            assertThat(fila.get("saldo_perdido_en")).isNotNull();
            assertThat(fila.get("saldo_perdido_por")).isEqualTo(idDe(UsuariosDemo.CORREO_DUENO));
            assertThat(((Number) fila.get("saldo_perdido_monto")).longValue()).isEqualTo(CALENTADO);
            saldos(mesero).andExpect(jsonPath("$", hasSize(0)));

            // Ya no se cobra ni se da por perdido otra vez.
            registrarPago(ana.sesion(), CALENTADO, ana.id()).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("SALDO_PERDIDO"));
            perdido(dueno, ana.sesion(), CALENTADO).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("SIN_SALDO"));
        }

        @Test
        @DisplayName("no se da por perdido: una mesa abierta, una con pagos por confirmar, una sin saldo ni una de otro negocio")
        void reglas() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana, false).andExpect(status().isOk());
            pedir(ana, calentado);
            perdido(dueno, ana.sesion(), CALENTADO).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("MESA_ABIERTA"));

            Comensal beto = entrar("Beto");
            confirmar(beto, false).andExpect(status().isOk());
            pedir(beto, tinto);
            mockMvc.perform(post("/api/comensal/pagos").with(con(beto.cookie())).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"comensales\": [%d], \"montoVisto\": %d, \"propina\": 0, \"metodo\": \"BREB\"}".formatted(beto.id(), TINTO)))
                    .andExpect(status().isOk());
            cerrar(ana.sesion()).andExpect(status().isNoContent());
            perdido(dueno, ana.sesion(), CALENTADO).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("SALDO_CON_PAGOS_POR_CONFIRMAR"))
                    .andExpect(jsonPath("$.detail").value("Primero confirma o marca \"No llegó\" en los pagos por confirmar."));

            Usuario otro = crearUsuario(Rol.DUENO, "otra-clave-larga");
            perdido(ingresar(otro.getCorreo(), "otra-clave-larga"), ana.sesion(), CALENTADO).andExpect(status().isNotFound());

            perdido(dueno, ana.sesion(), 0).andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("la base exige que vayan juntos y solo en una sesión cerrada (V8)")
        void restriccionV8() throws Exception {
            Comensal ana = entrar("Ana");
            em.flush();
            long laura = idDe(UsuariosDemo.CORREO_DUENO);
            // Abierta: no.
            falla(() -> jdbc.update("update sesion_mesa set saldo_perdido_en = now(), saldo_perdido_por = ?,"
                    + " saldo_perdido_monto = 100 where id = ?", laura, ana.sesion()));
            cerrar(ana.sesion()).andExpect(status().isNoContent());
            em.flush();
            // Cerrada, pero sin quién o con monto 0: tampoco.
            falla(() -> jdbc.update("update sesion_mesa set saldo_perdido_en = now(), saldo_perdido_monto = 100 where id = ?",
                    ana.sesion()));
            falla(() -> jdbc.update("update sesion_mesa set saldo_perdido_en = now(), saldo_perdido_por = ?,"
                    + " saldo_perdido_monto = 0 where id = ?", laura, ana.sesion()));
        }

        private Comensal sesionCerradaConSaldo() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana, false).andExpect(status().isOk());
            pedir(ana, calentado);
            cerrar(ana.sesion()).andExpect(status().isNoContent());
            return ana;
        }
    }

    // ---------------------------------------------------------------------------------------------

    private record Comensal(Cookie cookie, long id, long sesion) {
    }

    private Comensal entrar(String nombre) throws Exception {
        return entrarEn(MESA_1, nombre);
    }

    private Comensal entrarEn(String token, String nombre) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/mesas/{token}/comensales", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\": \"" + nombre + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return new Comensal(r.getResponse().getCookie(CookiesComensal.NOMBRE), numero(r, "$.yo.id"), numero(r, "$.idSesion"));
    }

    private ResultActions confirmar(Comensal comensal, boolean revisado) throws Exception {
        return mockMvc.perform(post("/api/personal/sesiones/{id}/confirmar", comensal.sesion()).with(con(mesero))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"comensales\": [%d], \"revisado\": %b}".formatted(comensal.id(), revisado)));
    }

    private boolean confirmado(Comensal comensal) {
        em.flush();
        return jdbc.queryForObject("select confirmado_en is not null from comensal where id = ?", Boolean.class, comensal.id());
    }

    private void pedir(Comensal comensal, long producto) throws Exception {
        mockMvc.perform(post("/api/comensal/carrito").with(con(comensal.cookie()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"idProducto\": %d, \"cantidad\": 1}".formatted(producto)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/comensal/pedidos").with(con(comensal.cookie()))).andExpect(status().isOk());
    }

    private void entregarTodo(long sesion) throws Exception {
        em.flush();
        Cookie cocina = sesionDemo(UsuariosDemo.CORREO_COCINA);
        for (Long pedido : jdbc.queryForList("select id from pedido where id_sesion = ?", Long.class, sesion)) {
            mockMvc.perform(post("/api/cocina/pedidos/{id}/listo", pedido).with(con(cocina))).andExpect(status().isOk());
            mockMvc.perform(post("/api/personal/pedidos/{id}/entregado", pedido).with(con(mesero))).andExpect(status().isOk());
        }
    }

    private ResultActions registrarPago(long sesion, long monto, long comensal) throws Exception {
        return mockMvc.perform(post("/api/personal/sesiones/{id}/pagos", sesion).with(con(mesero))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpoPago(monto, comensal)));
    }

    private static String cuerpoPago(long monto, long comensal) {
        return "{\"comensales\": [%d], \"montoVisto\": %d, \"propina\": 0, \"metodo\": \"EFECTIVO\"}".formatted(comensal, monto);
    }

    private ResultActions cerrar(long sesion) throws Exception {
        return mockMvc.perform(post("/api/personal/sesiones/{id}/cerrar", sesion).with(con(mesero))
                .contentType(MediaType.APPLICATION_JSON).content("{\"forzar\": true}"));
    }

    private ResultActions saldos(Cookie quien) throws Exception {
        return mockMvc.perform(get("/api/personal/saldos").with(con(quien))).andExpect(status().isOk());
    }

    private ResultActions perdido(Cookie quien, long sesion, long monto) throws Exception {
        return mockMvc.perform(post("/api/personal/sesiones/{id}/saldo/perdido", sesion).with(con(quien))
                .contentType(MediaType.APPLICATION_JSON).content("{\"montoVisto\": " + monto + "}"));
    }

    private ResultActions mesasDelLocal() throws Exception {
        return mockMvc.perform(get("/api/personal/mesas/todas").with(con(mesero))).andExpect(status().isOk());
    }

    private ResultActions abrir(int numero) throws Exception {
        long idMesa = jdbc.queryForObject("select id from mesa where numero = ? and id_negocio = ?", Long.class, numero, idCafeLaCeiba());
        return mockMvc.perform(post("/api/personal/mesas/{id}/abrir", idMesa).with(con(mesero)));
    }

    private String tokenDeMesa(int numero) {
        return jdbc.queryForObject("select token from mesa where numero = ? and id_negocio = ?", String.class, numero, idCafeLaCeiba());
    }

    private long idDe(String correo) {
        return jdbc.queryForObject("select id from usuario where correo = ?", Long.class, correo);
    }

    private long producto(String nombre) {
        return jdbc.queryForObject("select id from producto where nombre = ? and id_negocio = ?", Long.class, nombre, idCafeLaCeiba());
    }

    private static long numero(MvcResult r, String ruta) throws Exception {
        return ((Number) JsonPath.read(r.getResponse().getContentAsString(), ruta)).longValue();
    }
}
