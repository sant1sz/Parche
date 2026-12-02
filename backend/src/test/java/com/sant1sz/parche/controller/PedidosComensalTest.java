package com.sant1sz.parche.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sant1sz.parche.IntegracionTest;
import com.sant1sz.parche.config.UsuariosDemo;
import com.sant1sz.parche.model.Comensal;
import com.sant1sz.parche.model.EstadoPedido;
import com.sant1sz.parche.model.Pedido;
import com.sant1sz.parche.service.CookiesComensal;
import com.sant1sz.parche.service.PedidosComensalService;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** Menú, carrito por persona y "Pedir" desde la mesa. */
@DisplayName("Menú, carrito y pedidos del comensal")
class PedidosComensalTest extends IntegracionTest {

    private static final String MESA_1 = "hGo0Aj_ObuejR_d4UPJumA";

    @Autowired
    private EntityManager em;

    private Cookie ana;
    private long idAna;
    private long sesion;
    private long calentado;
    private long tinto;
    private long tamal;

    @BeforeEach
    void entrar() throws Exception {
        MvcResult r = unirse("Ana");
        ana = r.getResponse().getCookie(CookiesComensal.NOMBRE);
        idAna = numero(r, "$.yo.id");
        sesion = numero(r, "$.idSesion");
        calentado = producto("Calentado paisa");
        tinto = producto("Tinto");
        tamal = producto("Tamal antioqueño");
    }

    @Nested
    @DisplayName("menú")
    class Menu {

        @Test
        @DisplayName("trae las 5 categorías con los 30 productos; los agotados vienen marcados")
        void menuConAgotados() throws Exception {
            mockMvc.perform(get("/api/comensal/menu").with(con(ana)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.categorias.length()").value(5))
                    .andExpect(jsonPath("$.categorias[*].productos[*]").value(org.hamcrest.Matchers.hasSize(30)))
                    .andExpect(jsonPath("$.categorias[0].productos[?(@.nombre == 'Tamal antioqueño')].disponible")
                            .value(contains(false)));
        }

        @Test
        @DisplayName("sin cookie de comensal responde 401")
        void sinCookie() throws Exception {
            mockMvc.perform(get("/api/comensal/menu")).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("carrito")
    class Carrito {

        @Test
        @DisplayName("agregar el mismo producto sin nota suma; con otra nota es otra línea; la nota se limpia")
        void agregarYSumar() throws Exception {
            agregar(ana, calentado, 1, null).andExpect(status().isOk());
            agregar(ana, calentado, 2, "").andExpect(status().isOk());
            agregar(ana, calentado, 1, "  sin    chorizo ")
                    .andExpect(jsonPath("$.personas[0].carrito.length()").value(2))
                    .andExpect(jsonPath("$.personas[0].carrito[0].cantidad").value(3))
                    .andExpect(jsonPath("$.personas[0].carrito[0].nota").doesNotExist())
                    .andExpect(jsonPath("$.personas[0].carrito[1].nota").value("sin chorizo"))
                    .andExpect(jsonPath("$.personas[0].totalCarrito").value(4 * 18_000))
                    .andExpect(jsonPath("$.totalMesa").value(0));
        }

        @Test
        @DisplayName("un producto agotado no se agrega, y uno de otro negocio no existe")
        void agotadoYAjeno() throws Exception {
            agregar(ana, tamal, 1, null)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PRODUCTO_NO_DISPONIBLE"));
            long ajeno = datos().producto(datos().negocio(), 1_000);
            agregar(ana, ajeno, 1, null).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("cambiar y quitar solo funcionan con ítems del carrito propio")
        void soloLoPropio() throws Exception {
            long item = numero(agregar(ana, calentado, 1, null).andReturn(), "$.personas[0].carrito[0].id");
            Cookie beto = unirse("Beto").getResponse().getCookie(CookiesComensal.NOMBRE);

            cambiar(beto, item, 2, null).andExpect(status().isNotFound());
            mockMvc.perform(delete("/api/comensal/carrito/{id}", item).with(con(beto))).andExpect(status().isNotFound());

            cambiar(ana, item, 3, "bien caliente")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.personas[0].carrito[0].cantidad").value(3))
                    .andExpect(jsonPath("$.personas[0].carrito[0].nota").value("bien caliente"));
            mockMvc.perform(delete("/api/comensal/carrito/{id}", item).with(con(ana)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.personas[0].carrito.length()").value(0));
        }

        @Test
        @DisplayName("si al cambiar la nota una línea queda igual a otra, se juntan en una")
        void cambiarJunta() throws Exception {
            agregar(ana, calentado, 1, "sin chorizo");
            long item = numero(agregar(ana, calentado, 2, null).andReturn(), "$.personas[0].carrito[1].id");

            cambiar(ana, item, 2, " sin  chorizo")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.personas[0].carrito.length()").value(1))
                    .andExpect(jsonPath("$.personas[0].carrito[0].cantidad").value(3))
                    .andExpect(jsonPath("$.personas[0].carrito[0].nota").value("sin chorizo"));

            long otro = numero(agregar(ana, calentado, 1, null).andReturn(), "$.personas[0].carrito[1].id");
            cambiar(ana, otro, 48, "sin chorizo")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errores[0].campo").value("cantidad"));
        }

        @Test
        @DisplayName("límites: cantidad de 1 a 50, nota de 140 caracteres y 30 líneas por persona")
        void limites() throws Exception {
            agregar(ana, calentado, 0, null).andExpect(status().isBadRequest());
            agregar(ana, calentado, 51, null).andExpect(status().isBadRequest());
            agregar(ana, calentado, 1, "x".repeat(141))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errores[0].campo").value("nota"));
            agregar(ana, calentado, 40, null).andExpect(status().isOk());
            agregar(ana, calentado, 11, null)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errores[0].campo").value("cantidad"));

            for (int i = 2; i <= PedidosComensalService.MAXIMO_LINEAS_CARRITO; i++) {
                agregar(ana, tinto, 1, "nota " + i).andExpect(status().isOk());
            }
            agregar(ana, tinto, 1, "una más")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("CARRITO_LLENO"));
        }

        @Test
        @DisplayName("en el carrito se ve el precio vigente del producto")
        void precioVigente() throws Exception {
            agregar(ana, calentado, 1, null);
            jdbc.update("update producto set precio = 20000 where id = ?", calentado);
            em.clear();
            mesa(ana).andExpect(jsonPath("$.personas[0].carrito[0].precioUnitario").value(20_000));
        }
    }

    @Nested
    @DisplayName("pedir")
    class Pedir {

        @Test
        @DisplayName("envía todo el carrito como un pedido; con el carrito vacío responde 409")
        void pedirEnviaElCarrito() throws Exception {
            pedir(ana).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CARRITO_VACIO"));

            agregar(ana, calentado, 1, null);
            agregar(ana, tinto, 2, "sin azúcar");
            pedir(ana)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.personas[0].carrito.length()").value(0))
                    .andExpect(jsonPath("$.personas[0].pedidos.length()").value(1))
                    .andExpect(jsonPath("$.personas[0].pedidos[0].estado").value("RECIBIDO"))
                    .andExpect(jsonPath("$.personas[0].pedidos[0].items.length()").value(2))
                    .andExpect(jsonPath("$.personas[0].pedidos[0].items[1].nota").value("sin azúcar"))
                    .andExpect(jsonPath("$.personas[0].pedidos[0].total").value(18_000 + 2 * 3_500))
                    .andExpect(jsonPath("$.totalMesa").value(25_000));
        }

        @Test
        @DisplayName("el precio queda fijo al pedir, aunque el menú cambie después")
        void precioFijo() throws Exception {
            agregar(ana, calentado, 1, null);
            pedir(ana);
            jdbc.update("update producto set precio = 25000 where id = ?", calentado);
            em.clear();
            mesa(ana).andExpect(jsonPath("$.personas[0].pedidos[0].total").value(18_000));
        }

        @Test
        @DisplayName("si un producto se agotó estando en el carrito, no se envía nada y se dice cuál")
        void agotadoEnElCarrito() throws Exception {
            long item = numero(agregar(ana, calentado, 1, null).andReturn(), "$.personas[0].carrito[0].id");
            agregar(ana, tinto, 1, null);
            jdbc.update("update producto set disponible = false where id = ?", calentado);
            em.clear();

            pedir(ana)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PRODUCTO_NO_DISPONIBLE"))
                    .andExpect(jsonPath("$.items").value(contains((int) item)));
            mesa(ana)
                    .andExpect(jsonPath("$.personas[0].pedidos.length()").value(0))
                    .andExpect(jsonPath("$.personas[0].carrito[0].disponible").value(false));
        }

        @Test
        @DisplayName("con la cuenta pedida no se agrega ni se pide")
        void cuentaPedida() throws Exception {
            agregar(ana, calentado, 1, null);
            jdbc.update("update sesion_mesa set estado = 'CUENTA_PEDIDA', cuenta_pedida_en = now() where id = ?", sesion);
            em.clear();
            agregar(ana, tinto, 1, null).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CUENTA_PEDIDA"));
            pedir(ana).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CUENTA_PEDIDA"));
        }

        @Test
        @DisplayName("la mesa ve lo que elige y lo que pidió cada persona")
        void laMesaVeTodo() throws Exception {
            agregar(ana, calentado, 1, null);
            pedir(ana);
            Cookie beto = unirse("Beto").getResponse().getCookie(CookiesComensal.NOMBRE);
            agregar(beto, tinto, 2, null);

            mesa(beto)
                    .andExpect(jsonPath("$.personas[*].nombre").value(contains("Ana", "Beto")))
                    .andExpect(jsonPath("$.personas[0].pedidos[0].items[0].nombre").value("Calentado paisa"))
                    .andExpect(jsonPath("$.personas[1].carrito[0].cantidad").value(2))
                    .andExpect(jsonPath("$.totalMesa").value(18_000));
        }
    }

    @Nested
    @DisplayName("pedidos de comensales sin confirmar")
    class Retencion {

        @Test
        @DisplayName("el pedido espera al mesero; al confirmar a la persona, la cocina ya lo ve")
        void esperaAlMesero() throws Exception {
            agregar(ana, calentado, 1, null);
            pedir(ana).andExpect(jsonPath("$.personas[0].pedidos[0].enEspera").value(true));

            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
            mockMvc.perform(get("/api/personal/mesas").with(con(mesero)))
                    .andExpect(jsonPath("$[?(@.idSesion == %d)].pedidosPorConfirmar".formatted(sesion)).value(contains(1)));

            confirmar(mesero, idAna).andExpect(status().isOk()).andExpect(jsonPath("$.pedidosPorConfirmar").value(0));
            mesa(ana).andExpect(jsonPath("$.personas[0].pedidos[0].enEspera").value(false));
        }

        @Test
        @DisplayName("si el mesero quita a alguien sin confirmar, sus pedidos retenidos se cancelan")
        void quitarCancela() throws Exception {
            agregar(ana, calentado, 1, null);
            pedir(ana);
            retirar(sesionDemo(UsuariosDemo.CORREO_MESERO), idAna, 18_000, 0, false).andExpect(status().isOk());

            assertThat(jdbc.queryForList("select estado from pedido where id_comensal = ?", String.class, idAna))
                    .containsExactly("CANCELADO");
        }

        @Test
        @DisplayName("si el mesero quita a alguien ya confirmado, sus pedidos siguen y cuentan en la mesa")
        void quitarConfirmadoNoCancela() throws Exception {
            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
            Cookie beto = unirse("Beto").getResponse().getCookie(CookiesComensal.NOMBRE);
            confirmar(mesero, idAna);
            agregar(ana, calentado, 1, null);
            pedir(ana);
            agregar(ana, tinto, 1, null);
            retirar(mesero, idAna, 18_000, 3_500, true).andExpect(status().isOk());

            assertThat(jdbc.queryForList("select estado from pedido where id_comensal = ?", String.class, idAna))
                    .containsExactly("RECIBIDO");
            // Lo que tenía en el carrito (el tinto) se descarta: no llega a la cocina ni al total.
            assertThat(jdbc.queryForObject(
                    "select count(*) from item_pedido where id_comensal = ? and id_pedido is null", Integer.class, idAna))
                    .isZero();
            mesa(beto)
                    .andExpect(jsonPath("$.personas[0].nombre").value("Ana"))
                    .andExpect(jsonPath("$.personas[0].retirado").value(true))
                    .andExpect(jsonPath("$.personas[0].carrito.length()").value(0))
                    .andExpect(jsonPath("$.personas[0].pedidos[0].enEspera").value(false))
                    .andExpect(jsonPath("$.personas[1].retirado").value(false))
                    .andExpect(jsonPath("$.totalMesa").value(18_000));
        }

        @Test
        @DisplayName("el mesero ve cuánto pidió cada persona: pedidos enviados, sin cancelados ni carrito")
        void totalPorPersonaParaElMesero() throws Exception {
            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
            Cookie beto = unirse("Beto").getResponse().getCookie(CookiesComensal.NOMBRE);
            long idBeto = numero(mesa(beto).andReturn(), "$.idYo");
            confirmar(mesero, idAna);
            agregar(ana, calentado, 1, null);
            agregar(ana, tinto, 2, null);
            pedir(ana);
            agregar(ana, calentado, 1, null);
            agregar(beto, tinto, 1, null);
            pedir(beto);

            String ruta = "$[?(@.idSesion == %d)].comensales[?(@.id == %d)].totalPedido";
            mockMvc.perform(get("/api/personal/mesas").with(con(mesero)))
                    .andExpect(jsonPath(ruta.formatted(sesion, idAna)).value(contains(18_000 + 2 * 3_500)))
                    .andExpect(jsonPath(ruta.replace("totalPedido", "totalCarrito").formatted(sesion, idAna)).value(contains(18_000)))
                    .andExpect(jsonPath(ruta.formatted(sesion, idBeto)).value(contains(3_500)));

            jdbc.update("update pedido set estado = 'CANCELADO', cancelado_en = now() where id_comensal = ?", idBeto);
            em.clear();
            confirmar(mesero, idBeto)
                    .andExpect(jsonPath("$.comensales[?(@.id == %d)].totalPedido".formatted(idBeto)).value(contains(0)));
        }

        @Test
        @DisplayName("si sus pedidos, su carrito o su confirmación cambiaron desde que el mesero los vio, no se quita")
        void quitarConMontoViejo() throws Exception {
            Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
            agregar(ana, calentado, 1, null);
            pedir(ana);
            agregar(ana, tinto, 1, null);

            for (ResultActions viejo : List.of(
                    retirar(mesero, idAna, 0, 3_500, false),        // no había visto el pedido
                    retirar(mesero, idAna, 18_000, 0, false),       // no había visto el carrito
                    retirar(mesero, idAna, 18_000, 3_500, true))) { // la creía confirmada
                viejo.andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("MONTO_DESACTUALIZADO"));
            }
            mockMvc.perform(post("/api/personal/sesiones/{id}/comensales/{c}/retirar", sesion, idAna).with(con(mesero)))
                    .andExpect(status().isBadRequest());

            // Nada cambió: sigue en la mesa, su pedido sigue retenido y su carrito, intacto.
            mesa(ana).andExpect(jsonPath("$.personas[0].pedidos[0].estado").value("RECIBIDO"))
                    .andExpect(jsonPath("$.personas[0].carrito.length()").value(1));
            retirar(mesero, idAna, 18_000, 3_500, false).andExpect(status().isOk());

            // Otro mesero la quita de nuevo con lo que veía antes: ya no está, y no es un error.
            retirar(mesero, idAna, 18_000, 3_500, false)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.comensales[?(@.id == %d)]".formatted(idAna)).isEmpty());
        }

        @Test
        @DisplayName("quien se quitó sin haber pedido nada ya no aparece en la mesa")
        void quitarSinPedidosNoAparece() throws Exception {
            Cookie beto = unirse("Beto").getResponse().getCookie(CookiesComensal.NOMBRE);
            agregar(ana, calentado, 1, null);
            retirar(sesionDemo(UsuariosDemo.CORREO_MESERO), idAna, 0, 18_000, false).andExpect(status().isOk());

            mesa(beto)
                    .andExpect(jsonPath("$.personas.length()").value(1))
                    .andExpect(jsonPath("$.personas[0].nombre").value("Beto"));
        }

        @Test
        @DisplayName("criterio de la cocina: pedidos no cancelados de comensales confirmados, aunque después los quiten")
        void visibleParaLaCocina() {
            Instant ahora = Instant.now();
            Comensal sinConfirmar = new Comensal(1L, 1L, "Ana", (short) 1, "x".repeat(64), ahora);
            Comensal confirmado = new Comensal(1L, 1L, "Beto", (short) 2, "y".repeat(64), ahora);
            confirmado.confirmar(7L, ahora);
            Comensal retirado = new Comensal(1L, 1L, "Caro", (short) 3, "z".repeat(64), ahora);
            retirado.confirmar(7L, ahora);
            retirado.retirar(7L, ahora);
            Pedido recibido = new Pedido(1L, 1L, 1L, ahora);
            Pedido cancelado = new Pedido(1L, 1L, 1L, ahora);
            cancelado.cambiarEstado(EstadoPedido.CANCELADO, ahora);

            assertThat(PedidosComensalService.visibleParaLaCocina(recibido, sinConfirmar)).isFalse();
            assertThat(PedidosComensalService.visibleParaLaCocina(recibido, confirmado)).isTrue();
            assertThat(PedidosComensalService.visibleParaLaCocina(cancelado, confirmado)).isFalse();
            assertThat(PedidosComensalService.visibleParaLaCocina(recibido, retirado)).isTrue();
        }
    }

    @Nested
    @DisplayName("actividad de la sesión")
    class Actividad {

        @Test
        @DisplayName("cambiar el carrito o pedir cuenta como actividad solo si hay alguien confirmado en la mesa")
        void actividad() throws Exception {
            Instant inicio = ultimaActividad();
            reloj.avanzar(Duration.ofMinutes(5));
            agregar(ana, calentado, 1, null);
            assertThat(ultimaActividad()).as("sin nadie confirmado no extiende la sesión").isEqualTo(inicio);

            confirmar(sesionDemo(UsuariosDemo.CORREO_MESERO), idAna);
            reloj.avanzar(Duration.ofMinutes(5));
            pedir(ana);
            assertThat(ultimaActividad()).isAfter(inicio.plus(Duration.ofMinutes(9)));
        }

        private Instant ultimaActividad() {
            em.flush();
            return jdbc.queryForObject("select ultima_actividad_en from sesion_mesa where id = ?", java.sql.Timestamp.class, sesion)
                    .toInstant();
        }
    }

    // ---------------------------------------------------------------------------------------------

    private MvcResult unirse(String nombre) throws Exception {
        return mockMvc.perform(post("/api/mesas/{token}/comensales", MESA_1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\": \"" + nombre + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    private ResultActions agregar(Cookie comensal, long producto, int cantidad, String nota) throws Exception {
        String cuerpo = nota == null
                ? "{\"idProducto\": %d, \"cantidad\": %d}".formatted(producto, cantidad)
                : "{\"idProducto\": %d, \"cantidad\": %d, \"nota\": \"%s\"}".formatted(producto, cantidad, nota);
        return mockMvc.perform(post("/api/comensal/carrito").with(con(comensal))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private ResultActions cambiar(Cookie comensal, long item, int cantidad, String nota) throws Exception {
        String cuerpo = nota == null
                ? "{\"cantidad\": %d}".formatted(cantidad)
                : "{\"cantidad\": %d, \"nota\": \"%s\"}".formatted(cantidad, nota);
        return mockMvc.perform(patch("/api/comensal/carrito/{id}", item).with(con(comensal))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private ResultActions pedir(Cookie comensal) throws Exception {
        return mockMvc.perform(post("/api/comensal/pedidos").with(con(comensal)));
    }

    private ResultActions mesa(Cookie comensal) throws Exception {
        return mockMvc.perform(get("/api/comensal/mesa").with(con(comensal))).andExpect(status().isOk());
    }

    private ResultActions confirmar(Cookie personal, long comensal) throws Exception {
        return mockMvc.perform(post("/api/personal/sesiones/{id}/confirmar", sesion).with(con(personal))
                .contentType(MediaType.APPLICATION_JSON).content("{\"comensales\": [" + comensal + "]}"));
    }

    /** Quita a alguien con lo que el mesero tenía en el aviso: pedidos, carrito y si estaba confirmado. */
    private ResultActions retirar(Cookie personal, long comensal, long pedido, long carrito, boolean confirmado) throws Exception {
        return mockMvc.perform(post("/api/personal/sesiones/{id}/comensales/{c}/retirar", sesion, comensal).with(con(personal))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"totalPedido\": %d, \"totalCarrito\": %d, \"confirmado\": %b}".formatted(pedido, carrito, confirmado)));
    }

    private long producto(String nombre) {
        return jdbc.queryForObject("select id from producto where nombre = ? and id_negocio = ?", Long.class, nombre, idCafeLaCeiba());
    }

    private static long numero(MvcResult r, String ruta) throws Exception {
        return ((Number) JsonPath.read(r.getResponse().getContentAsString(), ruta)).longValue();
    }
}
