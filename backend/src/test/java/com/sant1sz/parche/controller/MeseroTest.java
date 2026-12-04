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
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("Modo mesero: atender sin celular")
class MeseroTest extends IntegracionTest {

    private static final String MESA_1 = "hGo0Aj_ObuejR_d4UPJumA";
    /** Precios de la demo (db/demo/R__demo_cafe_la_ceiba.sql). */
    private static final long TINTO = 3_500;
    private static final long CALENTADO = 18_000;

    private Cookie mesero;
    private long tinto;
    private long calentado;

    @BeforeEach
    void preparar() throws Exception {
        mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
        tinto = producto("Tinto");
        calentado = producto("Calentado paisa");
    }

    @Nested
    @DisplayName("abrir una mesa sin escaneo")
    class AbrirMesa {

        @Test
        @DisplayName("la lista trae las 12 mesas por número, con las ocupadas marcadas")
        void lista() throws Exception {
            entrar(MESA_1, "Ana");
            mockMvc.perform(get("/api/personal/mesas/todas").with(con(mesero)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(12)))
                    .andExpect(jsonPath("$[0].numero").value(1))
                    .andExpect(jsonPath("$[0].libre").value(false))
                    .andExpect(jsonPath("$[4].numero").value(5))
                    .andExpect(jsonPath("$[4].libre").value(true));
        }

        @Test
        @DisplayName("abre la mesa 5 sin personas; abrirla otra vez da 409 y quien escanea entra a esa misma sesión")
        void abrirLaMesa5() throws Exception {
            long sesion = numero(abrir(5).andExpect(status().isOk())
                    .andExpect(jsonPath("$.numeroMesa").value(5))
                    .andExpect(jsonPath("$.estado").value("ABIERTA"))
                    .andExpect(jsonPath("$.comensales", hasSize(0)))
                    .andReturn(), "$.idSesion");
            assertThat(jdbc.queryForObject("select abierta_por from sesion_mesa where id = ?", Long.class, sesion))
                    .isEqualTo(idDe(UsuariosDemo.CORREO_MESERO));
            mockMvc.perform(get("/api/personal/mesas").with(con(mesero)))
                    .andExpect(jsonPath("$[?(@.idSesion == %d)].numeroMesa".formatted(sesion)).value(contains(5)));

            abrir(5).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("MESA_OCUPADA"))
                    .andExpect(jsonPath("$.detail").value("La mesa 5 ya está abierta."));
            assertThat(entrar(tokenDeMesa(5), "Beto").sesion()).isEqualTo(sesion);
        }

        @Test
        @DisplayName("una mesa abandonada se cierra por inactividad y se abre otra, como al escanear")
        void abandonada() throws Exception {
            Comensal foto = entrar(tokenDeMesa(6), "Foto del QR");
            reloj.avanzar(Duration.ofMinutes(31));
            long nueva = numero(abrir(6).andExpect(status().isOk()).andReturn(), "$.idSesion");
            assertThat(nueva).isNotEqualTo(foto.sesion());
            assertThat(jdbc.queryForObject("select motivo_cierre from sesion_mesa where id = ?", String.class, foto.sesion()))
                    .isEqualTo("INACTIVIDAD");
        }

        @Test
        @DisplayName("una mesa de otro negocio no existe, y la cocina no abre mesas")
        void permisosYAislamiento() throws Exception {
            long ajena = datos().mesa(datos().negocio(), 1);
            mockMvc.perform(post("/api/personal/mesas/{id}/abrir", ajena).with(con(mesero))).andExpect(status().isNotFound());
            Cookie cocina = sesionDemo(UsuariosDemo.CORREO_COCINA);
            mockMvc.perform(get("/api/personal/mesas/todas").with(con(cocina))).andExpect(status().isForbidden());
            mockMvc.perform(post("/api/personal/mesas/{id}/abrir", idDeMesa(5)).with(con(cocina))).andExpect(status().isForbidden());

            Usuario otro = crearUsuario(Rol.MESERO, "otra-clave-larga");
            Cookie meseroAjeno = ingresar(otro.getCorreo(), "otra-clave-larga");
            mockMvc.perform(get("/api/personal/mesas/todas").with(con(meseroAjeno)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(0)));
            mockMvc.perform(post("/api/personal/mesas/{id}/abrir", idDeMesa(5)).with(con(meseroAjeno))).andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("agregar a alguien sin celular")
    class Agregar {

        @Test
        @DisplayName("queda confirmada, sin celular y sin token; su nombre se limpia como al escanear")
        void agregarADonaMarta() throws Exception {
            long sesion = numero(abrir(5).andReturn(), "$.idSesion");
            agregar(sesion, "  doña   Marta ").andExpect(status().isOk())
                    .andExpect(jsonPath("$.comensales[0].nombre").value("Doña Marta"))
                    .andExpect(jsonPath("$.comensales[0].confirmado").value(true))
                    .andExpect(jsonPath("$.comensales[0].sinCelular").value(true))
                    .andExpect(jsonPath("$.porConfirmar").value(0));
            Map<String, Object> fila = jdbc.queryForMap(
                    "select token_hash, agregado_por, confirmado_por from comensal where id_sesion = ?", sesion);
            assertThat(fila.get("token_hash")).isNull();
            assertThat(fila.get("agregado_por")).isEqualTo(idDe(UsuariosDemo.CORREO_MESERO));
            assertThat(fila.get("confirmado_por")).isEqualTo(idDe(UsuariosDemo.CORREO_MESERO));

            // Quien entra escaneando la ve en la mesa, marcada sin celular.
            Comensal ana = entrar(tokenDeMesa(5), "Ana");
            mockMvc.perform(get("/api/comensal/mesa").with(con(ana.cookie())))
                    .andExpect(jsonPath("$.personas[0].nombre").value("Doña Marta"))
                    .andExpect(jsonPath("$.personas[0].sinCelular").value(true))
                    .andExpect(jsonPath("$.personas[1].sinCelular").value(false));
        }

        @Test
        @DisplayName("valida el nombre, respeta el tope de 20 personas y cuenta como actividad")
        void reglas() throws Exception {
            long sesion = numero(abrir(5).andReturn(), "$.idSesion");
            // Los errores le hablan al mesero, no a quien escanea.
            agregar(sesion, "   ").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errores[0].mensaje").value("Escribe el nombre."));
            agregar(sesion, "x".repeat(41)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errores[0].mensaje").value("El nombre puede tener hasta 40 caracteres."));

            var abierta = jdbc.queryForObject("select abierta_en from sesion_mesa where id = ?", java.sql.Timestamp.class, sesion).toInstant();
            reloj.avanzar(Duration.ofMinutes(20));
            agregar(sesion, "Uno").andExpect(status().isOk());
            assertThat(jdbc.queryForObject("select ultima_actividad_en from sesion_mesa where id = ?", java.sql.Timestamp.class, sesion)
                    .toInstant()).isAfterOrEqualTo(abierta.plus(Duration.ofMinutes(20)));

            for (int i = 2; i <= 20; i++) {
                agregar(sesion, "Persona " + i).andExpect(status().isOk());
            }
            agregar(sesion, "Una más").andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("MESA_LLENA"))
                    .andExpect(jsonPath("$.detail").value("La mesa ya tiene 20 personas."));
        }

        @Test
        @DisplayName("en una sesión de otro negocio no existe, y la cocina no agrega personas")
        void permisosYAislamiento() throws Exception {
            long negocio = datos().negocio();
            long ajena = datos().sesion(negocio, datos().mesa(negocio, 1));
            agregar(ajena, "Doña Marta").andExpect(status().isNotFound());
            long sesion = numero(abrir(5).andReturn(), "$.idSesion");
            mockMvc.perform(post("/api/personal/sesiones/{id}/comensales", sesion).with(con(sesionDemo(UsuariosDemo.CORREO_COCINA)))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\": \"Doña Marta\"}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("pedir por otros")
    class PedirPorOtros {

        @Test
        @DisplayName("el pedido por Doña Marta va a la cocina y a su parte; las líneas iguales se juntan")
        void porDonaMarta() throws Exception {
            long sesion = numero(abrir(5).andReturn(), "$.idSesion");
            long marta = numero(agregar(sesion, "Doña Marta").andReturn(), "$.comensales[0].id");

            pedir(sesion, marta, """
                    [{"idProducto": %d, "cantidad": 1}, {"idProducto": %d, "cantidad": 1, "nota": "Sin azúcar"},
                     {"idProducto": %d, "cantidad": 1}, {"idProducto": %d, "cantidad": 1}]
                    """.formatted(tinto, tinto, tinto, calentado))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.pedidos", hasSize(1)))
                    .andExpect(jsonPath("$.pedidos[0].comensal").value("Doña Marta"))
                    .andExpect(jsonPath("$.pedidos[0].lineas", hasSize(3)))
                    .andExpect(jsonPath("$.cuenta.partes[0].consumo").value(3 * TINTO + CALENTADO))
                    .andExpect(jsonPath("$.comensales[0].totalPedido").value(3 * TINTO + CALENTADO));
            assertThat(jdbc.queryForObject("select pedido_por from pedido where id_comensal = ?", Long.class, marta))
                    .isEqualTo(idDe(UsuariosDemo.CORREO_MESERO));
            assertThat(jdbc.queryForList("select cantidad from item_pedido where id_comensal = ? and nota is null order by id",
                    Integer.class, marta)).containsExactly(2, 1);

            mockMvc.perform(get("/api/cocina/pedidos").with(con(sesionDemo(UsuariosDemo.CORREO_COCINA))))
                    .andExpect(jsonPath("$.mesas[?(@.numero == 5)].pedidos[*].id", hasSize(1)));
        }

        @Test
        @DisplayName("por alguien que tiene celular: su carrito no cambia y en su celular dice quién lo pidió")
        void porAlguienConCelular() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            mockMvc.perform(post("/api/comensal/carrito").with(con(ana.cookie()))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"idProducto\": %d, \"cantidad\": 1}".formatted(calentado)))
                    .andExpect(status().isOk());

            pedir(ana.sesion(), ana.id(), "[{\"idProducto\": %d, \"cantidad\": 2}]".formatted(tinto)).andExpect(status().isOk());

            mockMvc.perform(get("/api/comensal/mesa").with(con(ana.cookie())))
                    .andExpect(jsonPath("$.personas[0].carrito", hasSize(1)))
                    .andExpect(jsonPath("$.personas[0].carrito[0].idProducto").value(calentado))
                    .andExpect(jsonPath("$.personas[0].pedidos[0].pedidoPor").value("Andrés"))
                    .andExpect(jsonPath("$.personas[0].pedidos[0].enEspera").value(false))
                    .andExpect(jsonPath("$.personas[0].totalPedido").value(2 * TINTO));

            // Lo que pide ella misma no lleva nombre de mesero.
            mockMvc.perform(post("/api/comensal/pedidos").with(con(ana.cookie()))).andExpect(status().isOk());
            mockMvc.perform(get("/api/comensal/mesa").with(con(ana.cookie())))
                    .andExpect(jsonPath("$.personas[0].pedidos[1].pedidoPor").doesNotExist());
        }

        @Test
        @DisplayName("las mismas reglas que cuando pide la persona")
        void reglas() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            String uno = "[{\"idProducto\": %d, \"cantidad\": 1}]".formatted(tinto);

            pedir(ana.sesion(), ana.id(), uno).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("SIN_CONFIRMAR"))
                    .andExpect(jsonPath("$.detail").value("Confirma a Ana para pedir por ella."));
            confirmar(ana);

            pedir(ana.sesion(), ana.id(), "[{\"idProducto\": %d, \"cantidad\": 1}]".formatted(producto("Tamal antioqueño")))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PRODUCTO_NO_DISPONIBLE"))
                    .andExpect(jsonPath("$.detail").value("Se agotó: Tamal antioqueño. Quítalo para poder pedir."));
            long ajeno = datos().producto(datos().negocio(), 1_000);
            pedir(ana.sesion(), ana.id(), "[{\"idProducto\": %d, \"cantidad\": 1}]".formatted(ajeno)).andExpect(status().isNotFound());
            pedir(ana.sesion(), ana.id(), "[]").andExpect(status().isBadRequest());
            pedir(ana.sesion(), ana.id(), "[{\"idProducto\": %d, \"cantidad\": 0}]".formatted(tinto)).andExpect(status().isBadRequest());
            pedir(ana.sesion(), ana.id(), "[{\"idProducto\": %d, \"cantidad\": 30}, {\"idProducto\": %d, \"cantidad\": 21}]"
                    .formatted(tinto, tinto)).andExpect(status().isBadRequest());

            Comensal caro = entrar(tokenDeMesa(2), "Caro");
            pedir(ana.sesion(), caro.id(), uno).andExpect(status().isNotFound());

            mockMvc.perform(post("/api/comensal/cuenta/pedir").with(con(ana.cookie()))).andExpect(status().isOk());
            pedir(ana.sesion(), ana.id(), uno).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("CUENTA_PEDIDA"));
            assertThat(jdbc.queryForObject("select count(*) from pedido where id_sesion = ?", Long.class, ana.sesion())).isZero();
        }

        @Test
        @DisplayName("con la parte paga responde 409; como parte aparte va a \"Ana (2)\", que suma hasta que se paga, y luego \"Ana (3)\"")
        void nuevaParte() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            pedir(ana.sesion(), ana.id(), "[{\"idProducto\": %d, \"cantidad\": 1}]".formatted(tinto)).andExpect(status().isOk());
            registrarPago(ana.sesion(), TINTO, ana.id()).andExpect(status().isOk());

            String otro = "[{\"idProducto\": %d, \"cantidad\": 1}]".formatted(calentado);
            pedir(ana.sesion(), ana.id(), otro).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("PARTE_PAGADA"))
                    .andExpect(jsonPath("$.detail").value(
                            "La parte de Ana ya tiene un pago. Lo nuevo va a una parte aparte: revisa el pedido y envíalo otra vez."));

            MvcResult r = pedirComoNuevaParte(ana.sesion(), ana.id(), otro).andExpect(status().isOk())
                    .andExpect(jsonPath("$.comensales[1].nombre").value("Ana (2)"))
                    .andExpect(jsonPath("$.comensales[1].sinCelular").value(true))
                    .andExpect(jsonPath("$.comensales[1].totalPedido").value(CALENTADO))
                    .andExpect(jsonPath("$.comensales[0].totalPedido").value(TINTO))
                    .andReturn();
            long ana2 = numero(r, "$.comensales[1].id");

            // "Pedir algo más para Ana": suma a "Ana (2)", que sigue sin pagar, en vez de abrir otra parte.
            pedirComoNuevaParte(ana.sesion(), ana.id(), otro).andExpect(status().isOk())
                    .andExpect(jsonPath("$.comensales", hasSize(2)))
                    .andExpect(jsonPath("$.comensales[1].totalPedido").value(2 * CALENTADO));

            // Se cobra aparte, con "Registrar pago". Después, lo nuevo abre "Ana (3)", pidiendo desde Ana o
            // desde "Ana (2)", y las dos veces va a la misma.
            registrarPago(ana.sesion(), 2 * CALENTADO, ana2).andExpect(status().isOk());
            pedirComoNuevaParte(ana.sesion(), ana.id(), otro).andExpect(status().isOk())
                    .andExpect(jsonPath("$.comensales[2].nombre").value("Ana (3)"));
            pedirComoNuevaParte(ana.sesion(), ana2, otro).andExpect(status().isOk())
                    .andExpect(jsonPath("$.comensales", hasSize(3)))
                    .andExpect(jsonPath("$.comensales[2].totalPedido").value(2 * CALENTADO));
        }

        @Test
        @DisplayName("con la parte sin pagar, \"nuevaParte\" no abre otra: el pedido es de la persona")
        void nuevaParteSinPago() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            pedirComoNuevaParte(ana.sesion(), ana.id(), "[{\"idProducto\": %d, \"cantidad\": 1}]".formatted(tinto))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.comensales", hasSize(1)))
                    .andExpect(jsonPath("$.comensales[0].totalPedido").value(TINTO));
        }

        @Test
        @DisplayName("el nombre de la parte aparte salta el de alguien que ya no está pero tiene parte en la cuenta")
        void nuevaParteConRetirado() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            String uno = "[{\"idProducto\": %d, \"cantidad\": 1}]".formatted(tinto);
            pedir(ana.sesion(), ana.id(), uno).andExpect(status().isOk());
            registrarPago(ana.sesion(), TINTO, ana.id()).andExpect(status().isOk());
            long ana2 = numero(pedirComoNuevaParte(ana.sesion(), ana.id(), uno).andExpect(status().isOk()).andReturn(),
                    "$.comensales[1].id");
            // "Ana (2)" se va sin pagar: sigue en la cuenta, y su nombre no se repite.
            mockMvc.perform(post("/api/personal/sesiones/{s}/comensales/{c}/retirar", ana.sesion(), ana2).with(con(mesero))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"totalPedido\": %d, \"totalCarrito\": 0, \"confirmado\": true}".formatted(TINTO)))
                    .andExpect(status().isOk());
            pedirComoNuevaParte(ana.sesion(), ana.id(), uno).andExpect(status().isOk())
                    .andExpect(jsonPath("$.comensales[1].nombre").value("Ana (3)"));
        }

        @Test
        @DisplayName("en una sesión de otro negocio no existe, y la cocina no pide")
        void permisosYAislamiento() throws Exception {
            Comensal ana = entrar(MESA_1, "Ana");
            confirmar(ana);
            String uno = "[{\"idProducto\": %d, \"cantidad\": 1}]".formatted(tinto);
            mockMvc.perform(post("/api/personal/sesiones/{s}/comensales/{c}/pedidos", ana.sesion(), ana.id())
                            .with(con(sesionDemo(UsuariosDemo.CORREO_COCINA)))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"items\": " + uno + "}"))
                    .andExpect(status().isForbidden());

            Usuario otro = crearUsuario(Rol.MESERO, "otra-clave-larga");
            Cookie meseroAjeno = ingresar(otro.getCorreo(), "otra-clave-larga");
            mockMvc.perform(post("/api/personal/sesiones/{s}/comensales/{c}/pedidos", ana.sesion(), ana.id()).with(con(meseroAjeno))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"items\": " + uno + "}"))
                    .andExpect(status().isNotFound());
            mockMvc.perform(get("/api/personal/menu").with(con(meseroAjeno)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.categorias", hasSize(0)));
            assertThat(jdbc.queryForObject("select count(*) from pedido where id_sesion = ?", Long.class, ana.sesion())).isZero();
        }

        @Test
        @DisplayName("el menú del mesero es el de la mesa, con los agotados marcados")
        void menu() throws Exception {
            mockMvc.perform(get("/api/personal/menu").with(con(mesero)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.categorias", hasSize(5)))
                    .andExpect(jsonPath("$.categorias[*].productos[?(@.nombre == 'Tamal antioqueño')].disponible").value(contains(false)));
        }
    }

    // ---------------------------------------------------------------------------------------------

    private record Comensal(Cookie cookie, long id, long sesion) {
    }

    private Comensal entrar(String tokenMesa, String nombre) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/mesas/{token}/comensales", tokenMesa)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\": \"" + nombre + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return new Comensal(r.getResponse().getCookie(CookiesComensal.NOMBRE), numero(r, "$.yo.id"), numero(r, "$.idSesion"));
    }

    private void confirmar(Comensal comensal) throws Exception {
        mockMvc.perform(post("/api/personal/sesiones/{id}/confirmar", comensal.sesion()).with(con(mesero))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comensales\": [" + comensal.id() + "]}"))
                .andExpect(status().isOk());
    }

    private ResultActions abrir(int numeroMesa) throws Exception {
        return mockMvc.perform(post("/api/personal/mesas/{id}/abrir", idDeMesa(numeroMesa)).with(con(mesero)));
    }

    private ResultActions agregar(long sesion, String nombre) throws Exception {
        return mockMvc.perform(post("/api/personal/sesiones/{id}/comensales", sesion).with(con(mesero))
                .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\": \"" + nombre + "\"}"));
    }

    private ResultActions pedir(long sesion, long comensal, String items) throws Exception {
        return mockMvc.perform(post("/api/personal/sesiones/{s}/comensales/{c}/pedidos", sesion, comensal).with(con(mesero))
                .contentType(MediaType.APPLICATION_JSON).content("{\"items\": " + items + "}"));
    }

    private ResultActions pedirComoNuevaParte(long sesion, long comensal, String items) throws Exception {
        return mockMvc.perform(post("/api/personal/sesiones/{s}/comensales/{c}/pedidos", sesion, comensal).with(con(mesero))
                .contentType(MediaType.APPLICATION_JSON).content("{\"items\": " + items + ", \"nuevaParte\": true}"));
    }

    private ResultActions registrarPago(long sesion, long monto, long comensal) throws Exception {
        return mockMvc.perform(post("/api/personal/sesiones/{id}/pagos", sesion).with(con(mesero))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"comensales\": [%d], \"montoVisto\": %d, \"propina\": 0, \"metodo\": \"EFECTIVO\"}".formatted(comensal, monto)));
    }

    private long idDeMesa(int numero) {
        return jdbc.queryForObject("select id from mesa where numero = ? and id_negocio = ?", Long.class, numero, idCafeLaCeiba());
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
