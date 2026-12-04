package com.sant1sz.parche;

import static org.assertj.core.api.Assertions.assertThat;

import com.sant1sz.parche.config.PropiedadesSeguridad;
import com.sant1sz.parche.config.UsuariosDemo;
import com.sant1sz.parche.service.CookiesComensal;
import com.sant1sz.parche.service.TiempoRealService;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Tiempo real de punta a punta: un servidor de verdad (puerto aleatorio), conexiones SSE reales y
 * transacciones que sí hacen commit, porque los avisos salen después del commit. El latido es de
 * medio segundo y el pool de la base tiene 4 conexiones, para probar que las conexiones SSE no lo
 * ocupan. Borra lo que crea al terminar cada prueba.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "parche.tiempo-real.latido=PT0.5S",
                "parche.tiempo-real.maximo-por-comensal=3",
                "parche.tiempo-real.maximo-total=" + TiempoRealTest.MAXIMO_TOTAL,
                "spring.datasource.hikari.maximum-pool-size=" + TiempoRealTest.POOL
        })
@ActiveProfiles("demo")
@Import({TestcontainersConfiguration.class, RelojDePrueba.Configuracion.class})
@DisplayName("Tiempo real (SSE)")
class TiempoRealTest {

    static final int POOL = 4;
    static final int MAXIMO_TOTAL = 10;
    private static final String CONTRASENA = "demo-" + UUID.randomUUID();
    private static final String MESA_1 = "hGo0Aj_ObuejR_d4UPJumA";
    private static final String MESA_2 = "UNpYxN9KkvxDlc7z9edxJA";
    private static final Duration PRONTO = Duration.ofSeconds(3);
    private static final Duration UN_RATO = Duration.ofMillis(1500);

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        byte[] clave = new byte[32];
        new SecureRandom().nextBytes(clave);
        registro.add("parche.seguridad.jwt-secreto", () -> Base64.getEncoder().encodeToString(clave));
        registro.add("parche.seguridad.cookie-segura", () -> "false");
        registro.add("parche.demo.contrasena-personal", () -> CONTRASENA);
    }

    @LocalServerPort
    private int puerto;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RelojDePrueba reloj;

    @Autowired
    private TiempoRealService tiempoReal;

    @Autowired
    private DataSource baseDeDatos;

    @Autowired
    private PasswordEncoder encoder;

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final List<ClienteSse> abiertos = new ArrayList<>();

    @BeforeEach
    void empezarLimpio() {
        reloj.reiniciar();
    }

    @AfterEach
    void borrarLoCreado() throws Exception {
        abiertos.forEach(ClienteSse::close);
        reloj.reiniciar();
        jdbc.update("delete from llamado");
        jdbc.update("delete from pago_rechazado");
        jdbc.update("delete from pago");
        jdbc.update("delete from item_pedido");
        jdbc.update("delete from pedido");
        jdbc.update("delete from comensal");
        jdbc.update("delete from sesion_mesa");
        jdbc.update("update usuario set activo = true");
        esperarSinConexiones();
    }

    /** Las conexiones cerradas del lado del cliente salen del registro cuando el latido falla al escribirles. */
    private void esperarSinConexiones() throws InterruptedException {
        long hasta = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (tiempoReal.abiertas() > 0 && System.nanoTime() < hasta) {
            Thread.sleep(100);
        }
    }

    // ---------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("quién se puede conectar")
    class Acceso {

        @Test
        @DisplayName("sin cookie, con la cookie equivocada o con el rol de cocina, no hay conexión")
        void sinSesionValida() throws Exception {
            assertThat(abrir("/api/comensal/eventos", null).estado()).isEqualTo(401);
            assertThat(abrir("/api/personal/eventos", null).estado()).isEqualTo(401);

            String mesero = ingresar(UsuariosDemo.CORREO_MESERO);
            assertThat(abrir("/api/comensal/eventos", mesero).estado())
                    .as("la cookie del personal no sirve como comensal").isEqualTo(401);
            assertThat(abrir("/api/personal/eventos", ingresar(UsuariosDemo.CORREO_COCINA)).estado())
                    .as("la cocina tendrá su canal en el bloque 7").isEqualTo(403);
            assertThat(abrir("/api/comensal/eventos", CookiesComensal.NOMBRE + "=no-es-un-token").estado()).isEqualTo(401);
        }

        @Test
        @DisplayName("la conexión llega sin compresión ni caché y con un latido periódico")
        void cabecerasYLatido() throws Exception {
            ClienteSse ana = abrir("/api/comensal/eventos", unirse(MESA_1, "Ana"));
            assertThat(ana.estado()).isEqualTo(200);
            assertThat(ana.respuesta().headers().firstValue("Content-Type")).hasValueSatisfying(
                    tipo -> assertThat(tipo).startsWith("text/event-stream"));
            assertThat(ana.respuesta().headers().firstValue("Cache-Control")).contains("no-cache, no-transform");
            assertThat(ana.respuesta().headers().firstValue("X-Accel-Buffering")).contains("no");
            ana.esperar(TiempoRealService.EVENTO_CONECTADA, PRONTO);
            Thread.sleep(1600);
            assertThat(ana.latidos()).isGreaterThanOrEqualTo(2);
        }

        @Test
        @DisplayName("con el máximo por comensal (3), una conexión nueva reemplaza a la más vieja")
        void limitePorComensal() throws Exception {
            String ana = unirse(MESA_1, "Ana");
            List<ClienteSse> conexiones = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                conexiones.add(conectado("/api/comensal/eventos", ana));
            }
            // Una pestaña recargada deja atrás conexiones muertas: no por eso se queda sin tiempo real.
            ClienteSse nueva = conectado("/api/comensal/eventos", ana);
            conexiones.getFirst().esperarCierre(PRONTO);
            assertThat(conexiones.subList(1, 3)).noneMatch(ClienteSse::terminada);
            assertThat(nueva.terminada()).isFalse();
            assertThat(tiempoReal.abiertas()).isEqualTo(3);
        }

        @Test
        @DisplayName("con el máximo del servidor, una conexión más responde 429 con Retry-After")
        void limiteDelServidor() throws Exception {
            // Las conexiones de la prueba anterior tienen que haber salido ya: si no, ocupan lugares del tope.
            esperarSinConexiones();
            assertThat(tiempoReal.abiertas()).as("conexiones que quedaron de otra prueba").isZero();
            String mesero = ingresar(UsuariosDemo.CORREO_MESERO);
            for (int i = 0; i < MAXIMO_TOTAL; i++) {
                conectado("/api/personal/eventos", mesero);
            }
            ClienteSse una = abrir("/api/comensal/eventos", unirse(MESA_1, "Ana"));
            assertThat(una.estado()).isEqualTo(429);
            assertThat(una.respuesta().headers().firstValue("Retry-After")).contains("1");
        }
    }

    // ---------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("qué recibe cada uno")
    class Eventos {

        @Test
        @DisplayName("un cambio en la mesa le llega a toda la mesa y al personal del negocio, y a nadie más")
        void cambioEnLaMesa() throws Exception {
            String ana = unirse(MESA_1, "Ana");
            ClienteSse anaEnVivo = conectado("/api/comensal/eventos", ana);
            ClienteSse beto = conectado("/api/comensal/eventos", unirse(MESA_1, "Beto"));
            ClienteSse otraMesa = conectado("/api/comensal/eventos", unirse(MESA_2, "Caro"));
            ClienteSse mesero = conectado("/api/personal/eventos", ingresar(UsuariosDemo.CORREO_MESERO));
            OtroNegocio otro = otroNegocio();
            ClienteSse comensalAjeno = conectado("/api/comensal/eventos", unirse(otro.tokenMesa(), "Dani"));
            ClienteSse meseroAjeno = conectado("/api/personal/eventos", ingresar(otro.correoMesero()));
            vaciar(anaEnVivo, beto, otraMesa, mesero, comensalAjeno, meseroAjeno);

            long sesion = jdbc.queryForObject(
                    "select s.id from sesion_mesa s join mesa m on m.id = s.id_mesa where m.token = ?", Long.class, MESA_1);
            assertThat(post("/api/comensal/carrito", ana, "{\"idProducto\": %d, \"cantidad\": 1}".formatted(producto("Tinto"))))
                    .isEqualTo(200);

            anaEnVivo.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
            beto.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
            assertThat(mesero.esperar(TiempoRealService.EVENTO_MESAS, PRONTO).datos()).isEqualTo("{\"idSesion\":" + sesion + "}");
            otraMesa.sinEvento(TiempoRealService.EVENTO_MESA, UN_RATO);
            comensalAjeno.sinEvento(TiempoRealService.EVENTO_MESA, Duration.ZERO);
            meseroAjeno.sinEvento(TiempoRealService.EVENTO_MESAS, Duration.ZERO);
        }

        @Test
        @DisplayName("los avisos no llevan datos de la mesa: ni nombres ni montos")
        void avisosSinDatos() throws Exception {
            String ana = unirse(MESA_1, "Ana");
            ClienteSse beto = conectado("/api/comensal/eventos", unirse(MESA_1, "Beto"));
            vaciar(beto);
            post("/api/comensal/carrito", ana, "{\"idProducto\": %d, \"cantidad\": 2}".formatted(producto("Tinto")));
            assertThat(beto.esperar(TiempoRealService.EVENTO_MESA, PRONTO).datos()).isEqualTo("{}");
        }

        @Test
        @DisplayName("entrar, pedir y confirmar avisan a la mesa y al personal")
        void entrarPedirYConfirmar() throws Exception {
            String ana = unirse(MESA_1, "Ana");
            ClienteSse anaEnVivo = conectado("/api/comensal/eventos", ana);
            ClienteSse mesero = conectado("/api/personal/eventos", ingresar(UsuariosDemo.CORREO_MESERO));
            vaciar(anaEnVivo, mesero);

            unirse(MESA_1, "Beto");
            anaEnVivo.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
            mesero.esperar(TiempoRealService.EVENTO_MESAS, PRONTO);

            post("/api/comensal/carrito", ana, "{\"idProducto\": %d, \"cantidad\": 1}".formatted(producto("Tinto")));
            anaEnVivo.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
            assertThat(post("/api/comensal/pedidos", ana, "")).isEqualTo(200);
            anaEnVivo.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
            mesero.esperar(TiempoRealService.EVENTO_MESAS, PRONTO);

            String cookieMesero = ingresar(UsuariosDemo.CORREO_MESERO);
            long sesion = sesionDe(MESA_1);
            long idAna = jdbc.queryForObject("select id from comensal where nombre = 'Ana'", Long.class);
            assertThat(post("/api/personal/sesiones/%d/confirmar".formatted(sesion), cookieMesero,
                    "{\"comensales\": [" + idAna + "]}")).isEqualTo(200);
            anaEnVivo.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
        }

        @Test
        @DisplayName("un pago y su confirmación avisan a la mesa y al personal")
        void pagos() throws Exception {
            String cookieMesero = ingresar(UsuariosDemo.CORREO_MESERO);
            String ana = unirse(MESA_1, "Ana");
            long idAna = jdbc.queryForObject("select id from comensal where nombre = 'Ana'", Long.class);
            post("/api/personal/sesiones/%d/confirmar".formatted(sesionDe(MESA_1)), cookieMesero, "{\"comensales\": [" + idAna + "]}");
            post("/api/comensal/carrito", ana, "{\"idProducto\": %d, \"cantidad\": 1}".formatted(producto("Tinto")));
            post("/api/comensal/pedidos", ana, "");
            ClienteSse beto = conectado("/api/comensal/eventos", unirse(MESA_1, "Beto"));
            ClienteSse mesero = conectado("/api/personal/eventos", cookieMesero);
            vaciar(beto, mesero);

            assertThat(post("/api/comensal/pagos", ana,
                    "{\"comensales\": [%d], \"montoVisto\": 3500, \"propina\": 0, \"metodo\": \"BREB\"}".formatted(idAna)))
                    .isEqualTo(200);
            beto.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
            mesero.esperar(TiempoRealService.EVENTO_MESAS, PRONTO);

            long pago = jdbc.queryForObject("select id from pago where id_comensal_pagador = ?", Long.class, idAna);
            assertThat(post("/api/personal/pagos/%d/confirmar".formatted(pago), cookieMesero, "")).isEqualTo(200);
            beto.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
        }

        @Test
        @DisplayName("un llamado al mesero, \"Voy\" y \"Atendido\" avisan a la mesa y al personal; ni a la cocina ni a otra mesa")
        void llamados() throws Exception {
            String cookieMesero = ingresar(UsuariosDemo.CORREO_MESERO);
            String ana = unirse(MESA_1, "Ana");
            ClienteSse anaEnVivo = conectado("/api/comensal/eventos", ana);
            ClienteSse otraMesa = conectado("/api/comensal/eventos", unirse(MESA_2, "Caro"));
            ClienteSse mesero = conectado("/api/personal/eventos", cookieMesero);
            ClienteSse cocina = conectado("/api/cocina/eventos", ingresar(UsuariosDemo.CORREO_COCINA));
            OtroNegocio otro = otroNegocio();
            ClienteSse meseroAjeno = conectado("/api/personal/eventos", ingresar(otro.correoMesero()));
            vaciar(anaEnVivo, otraMesa, mesero, cocina, meseroAjeno);

            assertThat(post("/api/comensal/llamados", ana, "{\"motivo\": \"PREGUNTA\"}")).isEqualTo(200);
            assertThat(mesero.esperar(TiempoRealService.EVENTO_MESAS, PRONTO).datos()).isEqualTo("{\"idSesion\":" + sesionDe(MESA_1) + "}");
            anaEnVivo.esperar(TiempoRealService.EVENTO_MESA, PRONTO);

            long llamado = jdbc.queryForObject("select id from llamado", Long.class);
            assertThat(post("/api/personal/llamados/%d/voy".formatted(llamado), cookieMesero, "")).isEqualTo(200);
            anaEnVivo.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
            assertThat(post("/api/personal/llamados/%d/atendido".formatted(llamado), cookieMesero, "")).isEqualTo(200);
            anaEnVivo.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
            mesero.esperar(TiempoRealService.EVENTO_MESAS, PRONTO);

            otraMesa.sinEvento(TiempoRealService.EVENTO_MESA, UN_RATO);
            cocina.sinEvento(TiempoRealService.EVENTO_PEDIDOS, Duration.ZERO);
            meseroAjeno.sinEvento(TiempoRealService.EVENTO_MESAS, Duration.ZERO);
        }

        @Test
        @DisplayName("el mesero agrega a alguien sin celular y pide por ella: avisa a la mesa y al personal, y la cocina recibe el pedido")
        void modoMesero() throws Exception {
            String cookieMesero = ingresar(UsuariosDemo.CORREO_MESERO);
            String ana = unirse(MESA_1, "Ana");
            long sesion = sesionDe(MESA_1);
            ClienteSse anaEnVivo = conectado("/api/comensal/eventos", ana);
            ClienteSse otraMesa = conectado("/api/comensal/eventos", unirse(MESA_2, "Caro"));
            ClienteSse mesero = conectado("/api/personal/eventos", cookieMesero);
            ClienteSse cocina = conectado("/api/cocina/eventos", ingresar(UsuariosDemo.CORREO_COCINA));
            OtroNegocio otro = otroNegocio();
            ClienteSse meseroAjeno = conectado("/api/personal/eventos", ingresar(otro.correoMesero()));
            ClienteSse cocinaAjena = conectado("/api/cocina/eventos", ingresar(otro.correoCocina()));
            vaciar(anaEnVivo, otraMesa, mesero, cocina, meseroAjeno, cocinaAjena);

            assertThat(post("/api/personal/sesiones/%d/comensales".formatted(sesion), cookieMesero, "{\"nombre\": \"Doña Marta\"}"))
                    .isEqualTo(200);
            anaEnVivo.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
            mesero.esperar(TiempoRealService.EVENTO_MESAS, PRONTO);
            cocina.sinEvento(TiempoRealService.EVENTO_PEDIDOS, Duration.ZERO);

            long marta = jdbc.queryForObject("select id from comensal where nombre = 'Doña Marta'", Long.class);
            assertThat(post("/api/personal/sesiones/%d/comensales/%d/pedidos".formatted(sesion, marta), cookieMesero,
                    "{\"items\": [{\"idProducto\": %d, \"cantidad\": 1}]}".formatted(producto("Tinto")))).isEqualTo(200);
            cocina.esperar(TiempoRealService.EVENTO_PEDIDOS, PRONTO);
            anaEnVivo.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
            mesero.esperar(TiempoRealService.EVENTO_MESAS, PRONTO);

            otraMesa.sinEvento(TiempoRealService.EVENTO_MESA, UN_RATO);
            meseroAjeno.sinEvento(TiempoRealService.EVENTO_MESAS, Duration.ZERO);
            cocinaAjena.sinEvento(TiempoRealService.EVENTO_PEDIDOS, Duration.ZERO);
        }

        @Test
        @DisplayName("una operación que falla no avisa nada")
        void sinAvisoSiFalla() throws Exception {
            String ana = unirse(MESA_1, "Ana");
            ClienteSse beto = conectado("/api/comensal/eventos", unirse(MESA_1, "Beto"));
            vaciar(beto);
            // El tamal de la demo está agotado: 409 y nada cambia.
            assertThat(post("/api/comensal/carrito", ana, "{\"idProducto\": %d, \"cantidad\": 1}".formatted(producto("Tamal antioqueño"))))
                    .isEqualTo(409);
            beto.sinEvento(TiempoRealService.EVENTO_MESA, UN_RATO);
        }
    }

    // ---------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("cuándo se corta la conexión")
    class Cortes {

        @Test
        @DisplayName("al quitar a alguien, su conexión termina con \"fin\" y no puede volver a conectarse")
        void quitar() throws Exception {
            ClienteSse ana = conectado("/api/comensal/eventos", unirse(MESA_1, "Ana"));
            String beto = unirse(MESA_1, "Beto");
            ClienteSse betoEnVivo = conectado("/api/comensal/eventos", beto);
            vaciar(ana, betoEnVivo);

            long idBeto = jdbc.queryForObject("select id from comensal where nombre = 'Beto'", Long.class);
            assertThat(post("/api/personal/sesiones/%d/comensales/%d/retirar".formatted(sesionDe(MESA_1), idBeto),
                    ingresar(UsuariosDemo.CORREO_MESERO), "{\"totalPedido\": 0, \"totalCarrito\": 0, \"confirmado\": false}"))
                    .isEqualTo(200);

            betoEnVivo.esperar(TiempoRealService.EVENTO_FIN, PRONTO);
            betoEnVivo.esperarCierre(PRONTO);
            ana.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
            assertThat(ana.terminada()).isFalse();
            assertThat(abrir("/api/comensal/eventos", beto).estado()).isEqualTo(401);
        }

        @Test
        @DisplayName("al cerrar la mesa, todos terminan con \"fin\" y el personal recibe el aviso")
        void cerrarMesa() throws Exception {
            ClienteSse ana = conectado("/api/comensal/eventos", unirse(MESA_1, "Ana"));
            ClienteSse beto = conectado("/api/comensal/eventos", unirse(MESA_1, "Beto"));
            String cookieMesero = ingresar(UsuariosDemo.CORREO_MESERO);
            ClienteSse mesero = conectado("/api/personal/eventos", cookieMesero);
            vaciar(ana, beto, mesero);

            assertThat(post("/api/personal/sesiones/%d/cerrar".formatted(sesionDe(MESA_1)), cookieMesero, "")).isEqualTo(204);

            for (ClienteSse comensal : List.of(ana, beto)) {
                comensal.esperar(TiempoRealService.EVENTO_FIN, PRONTO);
                comensal.esperarCierre(PRONTO);
            }
            mesero.esperar(TiempoRealService.EVENTO_MESAS, PRONTO);
            assertThat(mesero.terminada()).isFalse();
        }

        @Test
        @DisplayName("si la mesa queda abandonada, el latido corta las conexiones")
        void mesaAbandonada() throws Exception {
            ClienteSse ana = conectado("/api/comensal/eventos", unirse(MESA_1, "Ana"));
            reloj.avanzar(Duration.ofMinutes(31));
            ana.esperar(TiempoRealService.EVENTO_FIN, PRONTO);
            ana.esperarCierre(PRONTO);
        }

        @Test
        @DisplayName("si desactivan a la persona del personal, el latido corta su conexión")
        void personalDesactivado() throws Exception {
            ClienteSse mesero = conectado("/api/personal/eventos", ingresar(UsuariosDemo.CORREO_MESERO));
            jdbc.update("update usuario set activo = false where correo = ?", UsuariosDemo.CORREO_MESERO);
            mesero.esperar(TiempoRealService.EVENTO_FIN, PRONTO);
            mesero.esperarCierre(PRONTO);
        }

        @Test
        @DisplayName("a la mitad de la vida del token, el personal reconecta y la reconexión renueva la cookie")
        void renovacionDelPersonal() throws Exception {
            String cookie = ingresar(UsuariosDemo.CORREO_MESERO);
            ClienteSse mesero = conectado("/api/personal/eventos", cookie);
            vaciar(mesero);
            mesero.sinEvento(TiempoRealService.EVENTO_RECONECTAR, UN_RATO);

            // El token dura 12 h: pasada la mitad, el latido pide reconectar (no "fin": la sesión sigue).
            reloj.avanzar(Duration.ofHours(6).plusMinutes(1));
            mesero.esperar(TiempoRealService.EVENTO_RECONECTAR, PRONTO);
            mesero.esperarCierre(PRONTO);

            ClienteSse otraVez = abrir("/api/personal/eventos", cookie);
            assertThat(otraVez.estado()).isEqualTo(200);
            assertThat(otraVez.respuesta().headers().allValues("Set-Cookie"))
                    .as("la reconexión pasó por el filtro de renovación")
                    .anySatisfy(c -> assertThat(c).startsWith(PropiedadesSeguridad.NOMBRE_COOKIE + "="));
            otraVez.esperar(TiempoRealService.EVENTO_CONECTADA, PRONTO);
            otraVez.sinEvento(TiempoRealService.EVENTO_RECONECTAR, UN_RATO);
        }
    }

    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("más conexiones SSE que el pool de la base no ocupan sus conexiones: una petición normal responde")
    void noOcupanElPool() throws Exception {
        String ana = unirse(MESA_1, "Ana");
        String mesero = ingresar(UsuariosDemo.CORREO_MESERO);
        String dueno = ingresar(UsuariosDemo.CORREO_DUENO);
        for (String cookie : List.of(ana, ana, ana, unirse(MESA_1, "Beto"), unirse(MESA_2, "Caro"), mesero, mesero, dueno)) {
            conectado(cookie.startsWith(CookiesComensal.NOMBRE) ? "/api/comensal/eventos" : "/api/personal/eventos", cookie);
        }
        assertThat(tiempoReal.abiertas()).isGreaterThan(POOL);

        HikariDataSource pool = (HikariDataSource) baseDeDatos;
        // Como máximo la del latido, que revalida con una conexión a la vez (puede coincidir con esta medición).
        assertThat(pool.getHikariPoolMXBean().getActiveConnections()).as("conexiones a la base en uso").isLessThanOrEqualTo(1);
        HttpResponse<String> menu = http.send(
                HttpRequest.newBuilder(url("/api/comensal/menu")).header("Cookie", ana).timeout(Duration.ofSeconds(5)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(menu.statusCode()).isEqualTo(200);
        // Varios latidos con todas abiertas: solo la revalidación del latido toma una conexión (una
        // sola, desde un solo hilo) y la devuelve enseguida.
        int muestras = 0;
        int enCero = 0;
        int maximo = 0;
        long hasta = System.nanoTime() + Duration.ofMillis(1600).toNanos();
        while (System.nanoTime() < hasta) {
            int activas = pool.getHikariPoolMXBean().getActiveConnections();
            maximo = Math.max(maximo, activas);
            enCero += activas == 0 ? 1 : 0;
            muestras++;
            Thread.sleep(10);
        }
        assertThat(maximo).as("conexiones a la base en uso, como máximo").isLessThanOrEqualTo(1);
        // La revalidación del latido (cada 0,5 s aquí) tarda más en una máquina lenta como la del CI:
        // basta con que la conexión se devuelva entre latidos, no con un porcentaje ajustado.
        assertThat(enCero).as("muestras sin ninguna conexión en uso, de " + muestras).isGreaterThan(muestras / 4);
        assertThat(post("/api/comensal/carrito", ana, "{\"idProducto\": %d, \"cantidad\": 1}".formatted(producto("Tinto"))))
                .isEqualTo(200);
    }

    // ---------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("la cocina")
    class Cocina {

        @Test
        @DisplayName("se conectan la cocina y el dueño; el mesero no")
        void acceso() throws Exception {
            conectado("/api/cocina/eventos", ingresar(UsuariosDemo.CORREO_COCINA));
            conectado("/api/cocina/eventos", ingresar(UsuariosDemo.CORREO_DUENO));
            assertThat(abrir("/api/cocina/eventos", ingresar(UsuariosDemo.CORREO_MESERO)).estado()).isEqualTo(403);
        }

        @Test
        @DisplayName("un pedido que se vuelve visible avisa a la cocina del negocio, y a ninguna otra")
        void pedidoVisible() throws Exception {
            String cookieMesero = ingresar(UsuariosDemo.CORREO_MESERO);
            ClienteSse cocina = conectado("/api/cocina/eventos", ingresar(UsuariosDemo.CORREO_COCINA));
            OtroNegocio otro = otroNegocio();
            ClienteSse cocinaAjena = conectado("/api/cocina/eventos", ingresar(otro.correoCocina()));

            // Ana pide sin estar confirmada: la cocina no lo ve todavía.
            String ana = unirse(MESA_1, "Ana");
            post("/api/comensal/carrito", ana, "{\"idProducto\": %d, \"cantidad\": 1}".formatted(producto("Tinto")));
            post("/api/comensal/pedidos", ana, "");
            vaciar(cocina, cocinaAjena);

            // Al confirmarla, su pedido retenido llega a la cocina.
            long idAna = jdbc.queryForObject("select id from comensal where nombre = 'Ana'", Long.class);
            post("/api/personal/sesiones/%d/confirmar".formatted(sesionDe(MESA_1)), cookieMesero, "{\"comensales\": [" + idAna + "]}");
            cocina.esperar(TiempoRealService.EVENTO_PEDIDOS, PRONTO);

            // Confirmada, un pedido nuevo le llega enseguida.
            post("/api/comensal/carrito", ana, "{\"idProducto\": %d, \"cantidad\": 1}".formatted(producto("Capuchino")));
            post("/api/comensal/pedidos", ana, "");
            cocina.esperar(TiempoRealService.EVENTO_PEDIDOS, PRONTO);
            cocinaAjena.sinEvento(TiempoRealService.EVENTO_PEDIDOS, UN_RATO);
        }

        @Test
        @DisplayName("un cambio de estado avisa a la cocina, a la mesa y al personal")
        void cambioDeEstado() throws Exception {
            String cookieMesero = ingresar(UsuariosDemo.CORREO_MESERO);
            String cookieCocina = ingresar(UsuariosDemo.CORREO_COCINA);
            String ana = unirse(MESA_1, "Ana");
            long idAna = jdbc.queryForObject("select id from comensal where nombre = 'Ana'", Long.class);
            post("/api/personal/sesiones/%d/confirmar".formatted(sesionDe(MESA_1)), cookieMesero, "{\"comensales\": [" + idAna + "]}");
            post("/api/comensal/carrito", ana, "{\"idProducto\": %d, \"cantidad\": 1}".formatted(producto("Tinto")));
            post("/api/comensal/pedidos", ana, "");
            long pedido = jdbc.queryForObject("select id from pedido where id_comensal = ?", Long.class, idAna);

            ClienteSse anaEnVivo = conectado("/api/comensal/eventos", ana);
            ClienteSse mesero = conectado("/api/personal/eventos", cookieMesero);
            ClienteSse cocina = conectado("/api/cocina/eventos", cookieCocina);
            vaciar(anaEnVivo, mesero, cocina);

            assertThat(post("/api/cocina/pedidos/%d/listo".formatted(pedido), cookieCocina, "")).isEqualTo(200);
            anaEnVivo.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
            mesero.esperar(TiempoRealService.EVENTO_MESAS, PRONTO);
            cocina.esperar(TiempoRealService.EVENTO_PEDIDOS, PRONTO);

            assertThat(post("/api/personal/pedidos/%d/entregado".formatted(pedido), cookieMesero, "")).isEqualTo(200);
            cocina.esperar(TiempoRealService.EVENTO_PEDIDOS, PRONTO);
            anaEnVivo.esperar(TiempoRealService.EVENTO_MESA, PRONTO);
        }

        @Test
        @DisplayName("si a la persona le quitan el rol de cocina, el latido corta su conexión")
        void rolCambiado() throws Exception {
            ClienteSse cocina = conectado("/api/cocina/eventos", ingresar(UsuariosDemo.CORREO_COCINA));
            jdbc.update("update usuario set rol = 'MESERO' where correo = ?", UsuariosDemo.CORREO_COCINA);
            try {
                cocina.esperar(TiempoRealService.EVENTO_FIN, PRONTO);
                cocina.esperarCierre(PRONTO);
            } finally {
                jdbc.update("update usuario set rol = 'COCINA' where correo = ?", UsuariosDemo.CORREO_COCINA);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Ayudas

    private record OtroNegocio(String tokenMesa, String correoMesero, String correoCocina) {
    }

    /** Otro negocio con una mesa y un mesero que puede ingresar. */
    private OtroNegocio otroNegocio() {
        DatosDePrueba datos = new DatosDePrueba(jdbc);
        long idNegocio = datos.negocio();
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.update("insert into mesa (id_negocio, numero, token) values (?, 1, ?)", idNegocio, token);
        String correo = "mesero-" + UUID.randomUUID() + "@prueba.example";
        jdbc.update("""
                insert into usuario (id_negocio, nombre, correo, hash_contrasena, rol)
                values (?, 'Mesero de otro negocio', ?, ?, 'MESERO')
                """, idNegocio, correo, encoder.encode(CONTRASENA));
        String correoCocina = "cocina-" + UUID.randomUUID() + "@prueba.example";
        jdbc.update("""
                insert into usuario (id_negocio, nombre, correo, hash_contrasena, rol)
                values (?, 'Cocina de otro negocio', ?, ?, 'COCINA')
                """, idNegocio, correoCocina, encoder.encode(CONTRASENA));
        return new OtroNegocio(token, correo, correoCocina);
    }

    private URI url(String ruta) {
        return URI.create("http://localhost:" + puerto + ruta);
    }

    private ClienteSse abrir(String ruta, String cookie) throws Exception {
        ClienteSse cliente = ClienteSse.abrir(http, url(ruta).toString(), cookie);
        abiertos.add(cliente);
        return cliente;
    }

    /** Abre la conexión y espera a que quede registrada. */
    private ClienteSse conectado(String ruta, String cookie) throws Exception {
        ClienteSse cliente = abrir(ruta, cookie);
        assertThat(cliente.estado()).as("estado al conectar a " + ruta).isEqualTo(200);
        cliente.esperar(TiempoRealService.EVENTO_CONECTADA, PRONTO);
        return cliente;
    }

    /** Descarta los avisos que ya llegaron (por ejemplo, los de quienes entraron antes). */
    private static void vaciar(ClienteSse... clientes) throws InterruptedException {
        Thread.sleep(400);
        for (ClienteSse cliente : clientes) {
            cliente.descartarPendientes();
        }
    }

    /** Entra a la mesa y devuelve la cookie del comensal ("parche_comensal=..."). */
    private String unirse(String tokenMesa, String nombre) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(url("/api/mesas/" + tokenMesa + "/comensales"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"nombre\": \"" + nombre + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(r.statusCode()).as("entrar a la mesa").isEqualTo(200);
        return cookie(r, CookiesComensal.NOMBRE);
    }

    /** Ingresa como personal y devuelve la cookie de sesión ("parche_sesion=..."). */
    private String ingresar(String correo) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(url("/api/auth/ingresar"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                "{\"correo\": \"%s\", \"contrasena\": \"%s\"}".formatted(correo, CONTRASENA)))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(r.statusCode()).as("ingresar").isEqualTo(200);
        return cookie(r, PropiedadesSeguridad.NOMBRE_COOKIE);
    }

    private int post(String ruta, String cookie, String cuerpo) throws Exception {
        HttpRequest.Builder peticion = HttpRequest.newBuilder(url(ruta)).header("Cookie", cookie);
        if (!cuerpo.isEmpty()) {
            peticion.header("Content-Type", "application/json");
        }
        return http.send(peticion.POST(HttpRequest.BodyPublishers.ofString(cuerpo)).build(), HttpResponse.BodyHandlers.discarding())
                .statusCode();
    }

    private static String cookie(HttpResponse<?> respuesta, String nombre) {
        return respuesta.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith(nombre + "="))
                .map(c -> c.substring(0, c.indexOf(';')))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Falta la cookie " + nombre));
    }

    private long producto(String nombre) {
        return jdbc.queryForObject(
                "select p.id from producto p join negocio n on n.id = p.id_negocio where p.nombre = ? and n.slug = 'cafe-la-ceiba'",
                Long.class, nombre);
    }

    private long sesionDe(String tokenMesa) {
        return jdbc.queryForObject("""
                select s.id from sesion_mesa s join mesa m on m.id = s.id_mesa
                where m.token = ? and s.estado <> 'CERRADA'
                """, Long.class, tokenMesa);
    }
}
