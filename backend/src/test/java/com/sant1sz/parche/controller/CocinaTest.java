package com.sant1sz.parche.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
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
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("Pantalla de cocina")
class CocinaTest extends IntegracionTest {

    private static final String MESA_1 = "hGo0Aj_ObuejR_d4UPJumA";
    private static final String MESA_2 = "UNpYxN9KkvxDlc7z9edxJA";

    private Cookie cocina;
    private Cookie mesero;
    private long tinto;
    private long calentado;

    @BeforeEach
    void preparar() throws Exception {
        cocina = sesionDemo(UsuariosDemo.CORREO_COCINA);
        mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
        tinto = producto("Tinto");
        calentado = producto("Calentado paisa");
    }

    @Nested
    @DisplayName("qué ve")
    class QueVe {

        @Test
        @DisplayName("solo pedidos de comensales confirmados; un retenido aparece al confirmarlo, ordenado por esa hora")
        void soloVisiblesYEnOrden() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            long pedidoAna = pedirCon(ana, calentado, 1, "sin chorizo");
            listar().andExpect(jsonPath("$.mesas").isEmpty());

            // Beto, en la mesa 2, está confirmado y pide cinco minutos después de Ana.
            reloj.avanzar(Duration.ofMinutes(5));
            Comensal beto = entrar(MESA_2, "Beto");
            confirmar(beto);
            pedirCon(beto, tinto, 2, null);

            // Ana se confirma después: su pedido es visible desde ahora, no desde que lo envió.
            reloj.avanzar(Duration.ofMinutes(1));
            confirmar(ana);

            MvcResult r = listar()
                    .andExpect(jsonPath("$.mesas.length()").value(2))
                    .andExpect(jsonPath("$.mesas[0].numero").value(2))
                    .andExpect(jsonPath("$.mesas[0].pedidos[0].estado").value("RECIBIDO"))
                    .andExpect(jsonPath("$.mesas[0].pedidos[0].lineas[0].cantidad").value(2))
                    .andExpect(jsonPath("$.mesas[0].pedidos[0].lineas[0].producto").value("Tinto"))
                    .andExpect(jsonPath("$.mesas[1].numero").value(1))
                    .andExpect(jsonPath("$.mesas[1].pedidos[0].id").value(pedidoAna))
                    .andExpect(jsonPath("$.mesas[1].pedidos[0].lineas[0].nota").value("sin chorizo"))
                    .andReturn();
            Instant visibleAna = Instant.parse(JsonPath.read(r.getResponse().getContentAsString(), "$.mesas[1].pedidos[0].visibleDesde"));
            Instant creadoAna = jdbc.queryForObject("select creado_en from pedido where id = ?", OffsetDateTime.class, pedidoAna).toInstant();
            assertThat(visibleAna).isAfter(creadoAna.plus(Duration.ofMinutes(5)));
        }

        @Test
        @DisplayName("sin nombres de comensales ni montos")
        void sinNombresNiMontos() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            pedirCon(ana, calentado, 1, null);
            String cuerpo = listar().andReturn().getResponse().getContentAsString();
            assertThat(cuerpo).contains("Calentado paisa").doesNotContain("Ana").doesNotContain("precio")
                    .doesNotContain("18000").doesNotContain("total");
        }

        @Test
        @DisplayName("la cocina de otro negocio no ve ni toca estos pedidos")
        void otroNegocio() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            long pedido = pedirCon(ana, tinto, 1, null);
            Usuario ajeno = crearUsuario(Rol.COCINA, CONTRASENA_DEMO);
            Cookie cocinaAjena = ingresar(ajeno.getCorreo(), CONTRASENA_DEMO);

            mockMvc.perform(get("/api/cocina/pedidos").with(con(cocinaAjena)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.mesas").isEmpty())
                    .andExpect(jsonPath("$.listos").isEmpty());
            accion(cocinaAjena, pedido, "empezar").andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("estados")
    class Estados {

        @Test
        @DisplayName("Empezar, Listo y Entregado; la mesa ve cada estado y un toque repetido responde 409")
        void flujoCompleto() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            long pedido = pedirCon(ana, calentado, 1, null);

            accion(cocina, pedido, "empezar").andExpect(status().isOk())
                    .andExpect(jsonPath("$.mesas[0].pedidos[0].estado").value("EN_PREPARACION"));
            mesaDe(ana).andExpect(jsonPath("$.personas[0].pedidos[0].estado").value("EN_PREPARACION"));
            accion(cocina, pedido, "empezar").andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("ESTADO_DESACTUALIZADO"));

            accion(cocina, pedido, "listo").andExpect(status().isOk())
                    .andExpect(jsonPath("$.mesas").isEmpty())
                    .andExpect(jsonPath("$.listos[0].id").value(pedido))
                    .andExpect(jsonPath("$.listos[0].numeroMesa").value(1));
            mesaDe(ana).andExpect(jsonPath("$.personas[0].pedidos[0].estado").value("LISTO"));

            mockMvc.perform(post("/api/personal/pedidos/{id}/entregado", pedido).with(con(mesero)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.pedidos").isEmpty());
            listar().andExpect(jsonPath("$.listos").isEmpty());
            mesaDe(ana).andExpect(jsonPath("$.personas[0].pedidos[0].estado").value("ENTREGADO"));
        }

        @Test
        @DisplayName("\"Ya está listo\" desde Nuevo pasa por Preparando en el mismo momento, con sus dos fechas")
        void directoAListo() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            long pedido = pedirCon(ana, tinto, 1, null);

            accion(cocina, pedido, "listo").andExpect(status().isOk()).andExpect(jsonPath("$.listos[0].id").value(pedido));
            var fechas = jdbc.queryForMap("select estado, en_preparacion_en, listo_en from pedido where id = ?", pedido);
            assertThat(fechas.get("estado")).isEqualTo("LISTO");
            assertThat(fechas.get("en_preparacion_en")).isNotNull().isEqualTo(fechas.get("listo_en"));
        }

        @Test
        @DisplayName("la cocina también puede marcar Entregado desde Listos para llevar")
        void cocinaEntrega() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            long pedido = pedirCon(ana, tinto, 1, null);
            accion(cocina, pedido, "listo");
            accion(cocina, pedido, "entregado").andExpect(status().isOk()).andExpect(jsonPath("$.listos").isEmpty());
        }

        @Test
        @DisplayName("permisos: el mesero no usa la cocina, la cocina no cancela, el dueño puede todo")
        void permisos() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            long pedido = pedirCon(ana, tinto, 1, null);

            mockMvc.perform(get("/api/cocina/pedidos").with(con(mesero))).andExpect(status().isForbidden());
            accion(mesero, pedido, "empezar").andExpect(status().isForbidden());
            mockMvc.perform(post("/api/personal/pedidos/{id}/cancelar", pedido).with(con(cocina))).andExpect(status().isForbidden());

            Cookie dueno = sesionDemo(UsuariosDemo.CORREO_DUENO);
            accion(dueno, pedido, "empezar").andExpect(status().isOk());
            mockMvc.perform(post("/api/personal/pedidos/{id}/cancelar", pedido).with(con(dueno))).andExpect(status().isOk());
        }
    }

    @Nested
    @DisplayName("cancelaciones")
    class Cancelaciones {

        @Test
        @DisplayName("el mesero cancela: la cocina lo ve tachado hasta \"Entendido\"")
        void cancelarYEntendido() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            long pedido = pedirCon(ana, calentado, 1, null);
            accion(cocina, pedido, "empezar");

            mockMvc.perform(post("/api/personal/pedidos/{id}/cancelar", pedido).with(con(mesero)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.pedidos").isEmpty());
            listar().andExpect(jsonPath("$.mesas[0].pedidos[0].id").value(pedido))
                    .andExpect(jsonPath("$.mesas[0].pedidos[0].cancelado").value(true))
                    .andExpect(jsonPath("$.mesas[0].pedidos[0].estado").value("CANCELADO"));
            mesaDe(ana).andExpect(jsonPath("$.personas[0].pedidos[0].estado").value("CANCELADO"));

            accion(cocina, pedido, "cancelacion-vista").andExpect(status().isOk()).andExpect(jsonPath("$.mesas").isEmpty());
            // Otra pantalla que todavía no se había enterado: no es un error.
            accion(cocina, pedido, "cancelacion-vista").andExpect(status().isOk());
        }

        @Test
        @DisplayName("un pedido listo no se cancela, y uno retenido no se toca desde aquí")
        void limites() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            long listo = pedirCon(ana, tinto, 1, null);
            accion(cocina, listo, "listo");
            mockMvc.perform(post("/api/personal/pedidos/{id}/cancelar", listo).with(con(mesero)))
                    .andExpect(status().isConflict());

            Comensal beto = entrar(MESA_1, "Beto");
            long retenido = pedirCon(beto, tinto, 1, null);
            mockMvc.perform(post("/api/personal/pedidos/{id}/cancelar", retenido).with(con(mesero)))
                    .andExpect(status().isNotFound());
            accion(cocina, retenido, "empezar").andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("con la mesa cerrada no se cancela; la cocina sí puede terminar y entregar lo que quedó")
        void mesaCerrada() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            long pedido = pedirCon(ana, calentado, 1, null);
            // Con consumo sin pagar y un pedido sin entregar: se cierra igual, a propósito.
            mockMvc.perform(post("/api/personal/sesiones/{id}/cerrar", ana.sesion()).with(con(mesero))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"forzar\": true}"))
                    .andExpect(status().isNoContent());

            mockMvc.perform(post("/api/personal/pedidos/{id}/cancelar", pedido).with(con(mesero)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("MESA_CERRADA"));
            accion(cocina, pedido, "listo").andExpect(status().isOk()).andExpect(jsonPath("$.listos[0].id").value(pedido));
            accion(cocina, pedido, "entregado").andExpect(status().isOk()).andExpect(jsonPath("$.listos").isEmpty());
        }

        @Test
        @DisplayName("la base no admite marcar como vista la cancelación de un pedido que no está cancelado")
        void restriccionV4() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            long pedido = pedirCon(ana, tinto, 1, null);
            falla(() -> jdbc.update("update pedido set cancelacion_vista_en = now() where id = ?", pedido));
        }
    }

    @Test
    @DisplayName("el mesero ve los pedidos de cada mesa que están en la cocina, con su estado")
    void vistaDelMesero() throws Exception {
        Comensal ana = entrar(MESA_1, "Ana");
        confirmar(ana);
        long pedido = pedirCon(ana, calentado, 2, "sin chorizo");
        Comensal beto = entrar(MESA_1, "Beto");
        pedirCon(beto, tinto, 1, null); // retenido: no está en la cocina
        accion(cocina, pedido, "empezar");

        mockMvc.perform(get("/api/personal/mesas").with(con(mesero)))
                .andExpect(jsonPath("$[0].pedidos.length()").value(1))
                .andExpect(jsonPath("$[0].pedidos[0].id").value(pedido))
                .andExpect(jsonPath("$[0].pedidos[0].estado").value("EN_PREPARACION"))
                .andExpect(jsonPath("$[0].pedidos[0].comensal").value("Ana"))
                .andExpect(jsonPath("$[0].pedidos[0].idComensal").value(ana.id()))
                .andExpect(jsonPath("$[0].pedidos[0].lineas[0].cantidad").value(2))
                .andExpect(jsonPath("$[0].pedidos[0].lineas[0].nota").value("sin chorizo"))
                .andExpect(jsonPath("$[*].pedidos[*].estado").value(contains("EN_PREPARACION")));
    }

    // ---------------------------------------------------------------------------------------------

    private record Comensal(Cookie cookie, long id, long sesion) {
    }

    private Comensal entrar(String mesa, String nombre) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/mesas/{token}/comensales", mesa)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\": \"" + nombre + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return new Comensal(r.getResponse().getCookie(CookiesComensal.NOMBRE), numero(r, "$.yo.id"), numero(r, "$.idSesion"));
    }

    private void confirmar(Comensal comensal) throws Exception {
        mockMvc.perform(post("/api/personal/sesiones/{id}/confirmar", comensal.sesion()).with(con(mesero))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comensales\": [" + comensal.id() + "]}"))
                .andExpect(status().isOk());
    }

    /** Agrega al carrito y pide; devuelve el id del pedido. */
    private long pedirCon(Comensal comensal, long producto, int cantidad, String nota) throws Exception {
        String cuerpo = nota == null
                ? "{\"idProducto\": %d, \"cantidad\": %d}".formatted(producto, cantidad)
                : "{\"idProducto\": %d, \"cantidad\": %d, \"nota\": \"%s\"}".formatted(producto, cantidad, nota);
        mockMvc.perform(post("/api/comensal/carrito").with(con(comensal.cookie()))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo)).andExpect(status().isOk());
        mockMvc.perform(post("/api/comensal/pedidos").with(con(comensal.cookie()))).andExpect(status().isOk());
        return jdbc.queryForObject("select max(id) from pedido where id_comensal = ?", Long.class, comensal.id());
    }

    private ResultActions listar() throws Exception {
        return mockMvc.perform(get("/api/cocina/pedidos").with(con(cocina))).andExpect(status().isOk());
    }

    private ResultActions accion(Cookie quien, long pedido, String accion) throws Exception {
        return mockMvc.perform(post("/api/cocina/pedidos/{id}/" + accion, pedido).with(con(quien)));
    }

    private ResultActions mesaDe(Comensal comensal) throws Exception {
        return mockMvc.perform(get("/api/comensal/mesa").with(con(comensal.cookie()))).andExpect(status().isOk());
    }

    private long producto(String nombre) {
        return jdbc.queryForObject("select id from producto where nombre = ? and id_negocio = ?", Long.class, nombre, idCafeLaCeiba());
    }

    private static long numero(MvcResult r, String ruta) throws Exception {
        return ((Number) JsonPath.read(r.getResponse().getContentAsString(), ruta)).longValue();
    }
}
