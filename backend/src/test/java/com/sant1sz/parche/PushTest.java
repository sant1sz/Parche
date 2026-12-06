package com.sant1sz.parche;

import static org.assertj.core.api.Assertions.assertThat;

import com.sant1sz.parche.config.PropiedadesSeguridad;
import com.sant1sz.parche.config.UsuariosDemo;
import com.sant1sz.parche.service.CifradoPush;
import com.sant1sz.parche.service.CookiesComensal;
import com.sant1sz.parche.service.DescifradoPush;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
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
import tools.jackson.databind.json.JsonMapper;

/**
 * Notificaciones push de punta a punta: un servidor de verdad (los avisos salen después del commit), un
 * servicio de push falso en 127.0.0.1 que guarda lo que recibe, y dispositivos falsos con sus propias
 * claves que descifran cada mensaje como lo haría el navegador. Se verifica también el JWT de VAPID de
 * cada envío con la clave pública del servidor.
 *
 * <p>Las claves VAPID se generan al azar en cada ejecución. El servicio falso es http y está en la
 * lista de permitidos solo aquí ({@code solo-https=false}); en producción solo hay https y los
 * servicios de Google, Apple, Mozilla y Microsoft.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "parche.push.servicios-permitidos=127.0.0.1",
                "parche.push.solo-https=false",
                "parche.push.espera=PT1S",
                "parche.push.contacto=mailto:pruebas@parche.example"
        })
@ActiveProfiles("demo")
@Import({TestcontainersConfiguration.class, RelojDePrueba.Configuracion.class})
@DisplayName("Notificaciones push")
class PushTest {

    private static final String CONTRASENA = "demo-" + UUID.randomUUID();
    private static final String MESA_1 = "hGo0Aj_ObuejR_d4UPJumA";
    private static final Duration PRONTO = Duration.ofSeconds(5);
    private static final Duration UN_RATO = Duration.ofMillis(1200);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final KeyPair VAPID = parP256();
    private static final ServicioDePush SERVICIO = new ServicioDePush();

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        byte[] clave = new byte[32];
        new SecureRandom().nextBytes(clave);
        registro.add("parche.seguridad.jwt-secreto", () -> Base64.getEncoder().encodeToString(clave));
        registro.add("parche.seguridad.cookie-segura", () -> "false");
        registro.add("parche.demo.contrasena-personal", () -> CONTRASENA);
        registro.add("parche.push.clave-publica", () -> CifradoPush.codificar(CifradoPush.crudo((ECPublicKey) VAPID.getPublic())));
        registro.add("parche.push.clave-privada", () -> CifradoPush.codificar(escalar((ECPrivateKey) VAPID.getPrivate())));
    }

    @LocalServerPort
    private int puerto;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RelojDePrueba reloj;

    @Autowired
    private PasswordEncoder encoder;

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @BeforeEach
    void empezarLimpio() {
        reloj.reiniciar();
        SERVICIO.reiniciar();
    }

    @AfterEach
    void borrarLoCreado() {
        reloj.reiniciar();
        jdbc.update("delete from suscripcion_push");
        jdbc.update("delete from llamado");
        jdbc.update("delete from pago_rechazado");
        jdbc.update("delete from pago");
        jdbc.update("delete from item_pedido");
        jdbc.update("delete from pedido");
        jdbc.update("delete from comensal");
        jdbc.update("delete from sesion_mesa");
        jdbc.update("update usuario set activo = true");
    }

    @AfterAll
    static void apagarServicio() {
        SERVICIO.apagar();
    }

    // ---------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("activar en un dispositivo")
    class Activar {

        @Test
        @DisplayName("la clave pública es la del servidor; sin sesión, 401")
        void clave() throws Exception {
            HttpResponse<String> r = get("/api/personal/push/clave", ingresar(UsuariosDemo.CORREO_COCINA));
            assertThat(r.statusCode()).isEqualTo(200);
            assertThat(JSON.readTree(r.body()).get("clavePublica").asString())
                    .isEqualTo(CifradoPush.codificar(CifradoPush.crudo((ECPublicKey) VAPID.getPublic())));
            assertThat(get("/api/personal/push/clave", null).statusCode()).isEqualTo(401);
        }

        @Test
        @DisplayName("se guarda con su persona y su negocio; el mismo dispositivo con otra persona pasa a ser de ella")
        void guardar() throws Exception {
            Dispositivo celular = new Dispositivo("celular");
            assertThat(suscribir(ingresar(UsuariosDemo.CORREO_MESERO), celular)).isEqualTo(204);
            assertThat(suscribir(ingresar(UsuariosDemo.CORREO_MESERO), celular)).as("renovar no duplica").isEqualTo(204);
            assertThat(duenoDe(celular)).isEqualTo(UsuariosDemo.CORREO_MESERO);
            assertThat(jdbc.queryForObject("""
                    select s.id_negocio = u.id_negocio from suscripcion_push s join usuario u on u.id = s.id_usuario
                    """, Boolean.class)).isTrue();

            assertThat(suscribir(ingresar(UsuariosDemo.CORREO_COCINA), celular)).isEqualTo(204);
            assertThat(jdbc.queryForObject("select count(*) from suscripcion_push", Integer.class)).isEqualTo(1);
            assertThat(duenoDe(celular)).isEqualTo(UsuariosDemo.CORREO_COCINA);
        }

        @Test
        @DisplayName("solo servicios de push permitidos, sin credenciales en la dirección, y claves válidas")
        void validaciones() throws Exception {
            String mesero = ingresar(UsuariosDemo.CORREO_MESERO);
            Dispositivo celular = new Dispositivo("celular");
            for (String endpoint : List.of(
                    "https://ataque.example/push/x",
                    "http://10.0.0.5/push/x",
                    "http://169.254.169.254/latest/meta-data",
                    "http://127.0.0.1.ataque.example/push/x",
                    "http://usuario:clave@127.0.0.1:" + SERVICIO.puerto() + "/push/x",
                    "file:///etc/passwd",
                    "no es una dirección")) {
                assertThat(put("/api/personal/push", mesero, cuerpo(endpoint, celular.p256dh(), celular.auth())))
                        .as(endpoint).isEqualTo(400);
            }
            byte[] fueraDeLaCurva = CifradoPush.decodificar(celular.p256dh());
            fueraDeLaCurva[64] ^= 1;
            assertThat(put("/api/personal/push", mesero, cuerpo(celular.endpoint(), CifradoPush.codificar(fueraDeLaCurva), celular.auth())))
                    .as("un punto que no está en la curva").isEqualTo(400);
            assertThat(put("/api/personal/push", mesero, cuerpo(celular.endpoint(), celular.p256dh(), "c2hvcnQ")))
                    .as("auth de menos de 16 bytes").isEqualTo(400);
            assertThat(put("/api/personal/push", mesero, "{\"endpoint\": \"" + celular.endpoint() + "\"}"))
                    .as("sin claves").isEqualTo(400);
            assertThat(jdbc.queryForObject("select count(*) from suscripcion_push", Integer.class)).isZero();
        }

        @Test
        @DisplayName("desactivar borra solo el dispositivo de la misma persona")
        void desactivar() throws Exception {
            String mesero = ingresar(UsuariosDemo.CORREO_MESERO);
            Dispositivo celular = new Dispositivo("celular");
            suscribir(mesero, celular);

            assertThat(delete("/api/personal/push", ingresar(UsuariosDemo.CORREO_COCINA), endpoint(celular))).isEqualTo(204);
            assertThat(jdbc.queryForObject("select count(*) from suscripcion_push", Integer.class)).as("de otra persona: no").isEqualTo(1);
            assertThat(delete("/api/personal/push", mesero, endpoint(celular))).isEqualTo(204);
            assertThat(jdbc.queryForObject("select count(*) from suscripcion_push", Integer.class)).isZero();
        }

        @Test
        @DisplayName("\"Probar\" llega a este dispositivo; con un dispositivo ajeno, 409")
        void probar() throws Exception {
            String mesero = ingresar(UsuariosDemo.CORREO_MESERO);
            Dispositivo celular = new Dispositivo("celular");
            Dispositivo ajeno = new Dispositivo("ajeno");
            suscribir(mesero, celular);
            suscribir(ingresar(UsuariosDemo.CORREO_COCINA), ajeno);

            assertThat(post("/api/personal/push/prueba", mesero, endpoint(celular))).isEqualTo(204);
            Recibido prueba = SERVICIO.esperar(celular, PRONTO);
            assertThat(prueba.mensaje()).containsEntry("titulo", "Prueba").containsEntry("cuerpo", "Así te llegan los avisos.");
            assertThat(post("/api/personal/push/prueba", mesero, endpoint(ajeno))).isEqualTo(409);
            SERVICIO.nadaPara(ajeno, UN_RATO);
        }
    }

    // ---------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("qué le llega a quién")
    class Avisos {

        @Test
        @DisplayName("un llamado: al mesero y al dueño, cifrado, urgente, con VAPID; a la cocina no")
        void llamado() throws Exception {
            Dispositivo mesero = new Dispositivo("mesero");
            Dispositivo dueno = new Dispositivo("dueno");
            Dispositivo cocina = new Dispositivo("cocina");
            suscribir(ingresar(UsuariosDemo.CORREO_MESERO), mesero);
            suscribir(ingresar(UsuariosDemo.CORREO_DUENO), dueno);
            suscribir(ingresar(UsuariosDemo.CORREO_COCINA), cocina);
            String ana = unirse(MESA_1, "Ana");
            SERVICIO.esperar(mesero, PRONTO); // "Alguien espera confirmación"
            SERVICIO.esperar(dueno, PRONTO);
            int numero = numeroDe(MESA_1);

            assertThat(post("/api/comensal/llamados", ana, "{\"motivo\": \"PREGUNTA\"}")).isEqualTo(200);

            for (Dispositivo quien : List.of(mesero, dueno)) {
                Recibido r = SERVICIO.esperar(quien, PRONTO);
                assertThat(r.mensaje()).containsExactlyInAnyOrderEntriesOf(Map.of(
                        "titulo", "Mesa " + numero,
                        "cuerpo", "Llamado al mesero",
                        "etiqueta", "mesa-" + numero + "-llamado",
                        "abrir", "/personal/mesas"));
                assertThat(r.mensaje().toString()).as("sin nombres").doesNotContain("Ana");
                assertThat(r.cabecera("TTL")).isEqualTo("300");
                assertThat(r.cabecera("Urgency")).isEqualTo("high");
                assertThat(r.cabecera("Topic")).isEqualTo("mesa-" + numero + "-llamado");
                assertThat(r.cabecera("Content-Encoding")).isEqualTo("aes128gcm");
                verificarVapid(r.cabecera("Authorization"));
            }
            SERVICIO.nadaPara(cocina, UN_RATO);

            // "Recordar al mesero" después de 3 minutos: reemplaza al llamado (misma etiqueta).
            reloj.avanzar(Duration.ofMinutes(3).plusSeconds(1));
            assertThat(post("/api/comensal/llamados/recordar", ana, "")).isEqualTo(200);
            Recibido recordatorio = SERVICIO.esperar(mesero, PRONTO);
            assertThat(recordatorio.mensaje()).containsEntry("cuerpo", "Siguen esperando al mesero")
                    .containsEntry("etiqueta", "mesa-" + numero + "-llamado");
        }

        @Test
        @DisplayName("\"Alguien espera confirmación\": como mucho una vez por minuto por mesa")
        void porConfirmar() throws Exception {
            Dispositivo mesero = new Dispositivo("mesero");
            suscribir(ingresar(UsuariosDemo.CORREO_MESERO), mesero);

            unirse(MESA_1, "Ana");
            Recibido r = SERVICIO.esperar(mesero, PRONTO);
            assertThat(r.mensaje()).containsEntry("cuerpo", "Alguien espera confirmación");
            assertThat(r.cabecera("Urgency")).isEqualTo("high");

            unirse(MESA_1, "Beto");
            SERVICIO.nadaPara(mesero, UN_RATO);

            reloj.avanzar(Duration.ofSeconds(61));
            unirse(MESA_1, "Caro");
            assertThat(SERVICIO.esperar(mesero, PRONTO).mensaje()).containsEntry("cuerpo", "Alguien espera confirmación");
        }

        @Test
        @DisplayName("un pedido nuevo: a la cocina y al dueño, también el retenido al confirmar; al mesero no")
        void pedidos() throws Exception {
            String cookieMesero = ingresar(UsuariosDemo.CORREO_MESERO);
            Dispositivo mesero = new Dispositivo("mesero");
            Dispositivo cocina = new Dispositivo("cocina");
            Dispositivo dueno = new Dispositivo("dueno");
            suscribir(ingresar(UsuariosDemo.CORREO_COCINA), cocina);
            suscribir(ingresar(UsuariosDemo.CORREO_DUENO), dueno);
            String ana = unirse(MESA_1, "Ana");
            confirmar(cookieMesero, "Ana");
            suscribir(cookieMesero, mesero);
            SERVICIO.vaciar(dueno);
            int numero = numeroDe(MESA_1);

            pedir(ana, "Tinto");
            for (Dispositivo quien : List.of(cocina, dueno)) {
                Recibido r = SERVICIO.esperar(quien, PRONTO);
                assertThat(r.mensaje()).containsEntry("titulo", "Mesa " + numero).containsEntry("cuerpo", "Pedido nuevo")
                        .containsEntry("abrir", "/personal/cocina").containsEntry("etiqueta", "mesa-" + numero + "-pedido");
                assertThat(r.cabecera("TTL")).isEqualTo("600");
                assertThat(r.cabecera("Urgency")).isEqualTo("normal");
            }
            SERVICIO.nadaPara(mesero, UN_RATO);

            // Quien no está confirmado pide: la cocina no lo ve todavía, así que no hay aviso.
            reloj.avanzar(Duration.ofSeconds(61));
            String beto = unirse(MESA_1, "Beto");
            SERVICIO.vaciar(dueno);
            pedir(beto, "Tinto");
            SERVICIO.nadaPara(cocina, UN_RATO);
            // Al confirmarlo, su pedido llega a la cocina.
            confirmar(cookieMesero, "Beto");
            assertThat(SERVICIO.esperar(cocina, PRONTO).mensaje()).containsEntry("cuerpo", "Pedido nuevo");
        }

        @Test
        @DisplayName("un pago avisado: \"Pago por confirmar\" al mesero")
        void pago() throws Exception {
            String cookieMesero = ingresar(UsuariosDemo.CORREO_MESERO);
            Dispositivo mesero = new Dispositivo("mesero");
            String ana = unirse(MESA_1, "Ana");
            long idAna = confirmar(cookieMesero, "Ana");
            pedir(ana, "Tinto");
            suscribir(cookieMesero, mesero);

            assertThat(post("/api/comensal/pagos", ana,
                    "{\"comensales\": [%d], \"montoVisto\": 3500, \"propina\": 0, \"metodo\": \"BREB\"}".formatted(idAna)))
                    .isEqualTo(200);
            Recibido r = SERVICIO.esperar(mesero, PRONTO);
            assertThat(r.mensaje()).containsEntry("cuerpo", "Pago por confirmar")
                    .containsEntry("etiqueta", "mesa-" + numeroDe(MESA_1) + "-pago");
            assertThat(r.mensaje().toString()).as("sin montos").doesNotContain("3500").doesNotContain("3.500");
        }

        @Test
        @DisplayName("nada a otro negocio")
        void otroNegocio() throws Exception {
            Dispositivo ajeno = new Dispositivo("ajeno");
            suscribir(ingresar(meseroDeOtroNegocio()), ajeno);
            Dispositivo mesero = new Dispositivo("mesero");
            suscribir(ingresar(UsuariosDemo.CORREO_MESERO), mesero);

            String ana = unirse(MESA_1, "Ana");
            post("/api/comensal/llamados", ana, "{}");
            SERVICIO.esperar(mesero, PRONTO);
            SERVICIO.esperar(mesero, PRONTO);
            SERVICIO.nadaPara(ajeno, UN_RATO);
        }
    }

    // ---------------------------------------------------------------------------------------------

    @Nested
    @DisplayName("una falla de push nunca rompe nada")
    class Fallas {

        @Test
        @DisplayName("un servicio lento o caído: la acción responde enseguida y los demás reciben igual")
        void servicioLentoOCaido() throws Exception {
            Dispositivo lento = new Dispositivo("lento");
            Dispositivo caido = Dispositivo.en("http://127.0.0.1:" + puertoCerrado() + "/push/caido");
            Dispositivo bien = new Dispositivo("bien");
            SERVICIO.demorar(lento, Duration.ofSeconds(3));
            suscribir(ingresar(UsuariosDemo.CORREO_MESERO), lento);
            suscribir(ingresar(UsuariosDemo.CORREO_DUENO), caido);
            String ana = unirse(MESA_1, "Ana");
            Thread.sleep(UN_RATO.toMillis()); // pasa el aviso de "por confirmar"
            suscribir(ingresar(UsuariosDemo.CORREO_DUENO), bien);

            long inicio = System.nanoTime();
            assertThat(post("/api/comensal/llamados", ana, "{}")).isEqualTo(200);
            assertThat(Duration.ofNanos(System.nanoTime() - inicio)).as("el llamado no espera al push").isLessThan(Duration.ofMillis(800));

            assertThat(SERVICIO.esperar(bien, PRONTO).mensaje()).containsEntry("cuerpo", "Llamado al mesero");
            assertThat(jdbc.queryForObject("select count(*) from suscripcion_push", Integer.class))
                    .as("una falla de red no borra suscripciones").isEqualTo(3);
        }

        @Test
        @DisplayName("404 o 410 del servicio de push: la suscripción se borra")
        void suscripcionVencida() throws Exception {
            Dispositivo vencido = new Dispositivo("vencido");
            SERVICIO.responder(vencido, 410);
            Dispositivo borrado = new Dispositivo("borrado");
            SERVICIO.responder(borrado, 404);
            suscribir(ingresar(UsuariosDemo.CORREO_MESERO), vencido);
            suscribir(ingresar(UsuariosDemo.CORREO_DUENO), borrado);

            unirse(MESA_1, "Ana");
            SERVICIO.esperar(vencido, PRONTO);
            SERVICIO.esperar(borrado, PRONTO);
            esperarHasta(() -> jdbc.queryForObject("select count(*) from suscripcion_push", Integer.class) == 0);
        }

        @Test
        @DisplayName("30 días sin verse, o un usuario inactivo: no se le envía y se borra")
        void vencidasEInactivas() throws Exception {
            Dispositivo viejo = new Dispositivo("viejo");
            Dispositivo inactivo = new Dispositivo("inactivo");
            Dispositivo vigente = new Dispositivo("vigente");
            suscribir(ingresar(UsuariosDemo.CORREO_MESERO), viejo);
            suscribir(ingresar(UsuariosDemo.CORREO_DUENO), vigente);
            String otroMesero = crearMesero();
            suscribir(ingresar(otroMesero), inactivo);
            jdbc.update("update suscripcion_push set vista_en = now() - interval '31 days' where endpoint = ?", viejo.endpoint());
            jdbc.update("update usuario set activo = false where correo = ?", otroMesero);

            unirse(MESA_1, "Ana");
            SERVICIO.esperar(vigente, PRONTO);
            SERVICIO.nadaPara(viejo, UN_RATO);
            SERVICIO.nadaPara(inactivo, Duration.ZERO);
            assertThat(jdbc.queryForList("select endpoint from suscripcion_push", String.class)).containsExactly(vigente.endpoint());
        }
    }

    @Test
    @DisplayName("una suscripción guardada con un servicio que ya no está permitido no recibe nada")
    void listaQueCambio() throws Exception {
        Dispositivo mesero = new Dispositivo("mesero");
        suscribir(ingresar(UsuariosDemo.CORREO_MESERO), mesero);
        jdbc.update("update suscripcion_push set endpoint = 'https://ya-no.example/push/x'");
        unirse(MESA_1, "Ana");
        esperarHasta(() -> jdbc.queryForObject("select count(*) from suscripcion_push", Integer.class) == 0);
        SERVICIO.nadaPara(mesero, Duration.ZERO);
    }

    // ---------------------------------------------------------------------------------------------
    // El JWT de VAPID

    /** "vapid t=<JWT>, k=<clave>": firma ES256 válida con la clave del servidor, para este servicio, por menos de 24 h. */
    private void verificarVapid(String autorizacion) throws Exception {
        String clave = CifradoPush.codificar(CifradoPush.crudo((ECPublicKey) VAPID.getPublic()));
        assertThat(autorizacion).startsWith("vapid t=").endsWith(", k=" + clave);
        String[] partes = autorizacion.substring("vapid t=".length(), autorizacion.indexOf(", k=")).split("\\.");
        Signature firma = Signature.getInstance("SHA256withECDSAinP1363Format");
        firma.initVerify(VAPID.getPublic());
        firma.update((partes[0] + "." + partes[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(firma.verify(CifradoPush.decodificar(partes[2]))).as("firma del JWT").isTrue();
        var datos = JSON.readTree(CifradoPush.decodificar(partes[1]));
        assertThat(datos.get("aud").asString()).isEqualTo("http://127.0.0.1:" + SERVICIO.puerto());
        assertThat(datos.get("sub").asString()).isEqualTo("mailto:pruebas@parche.example");
        long exp = datos.get("exp").asLong();
        assertThat(Instant.ofEpochSecond(exp)).isAfter(reloj.instant()).isBefore(reloj.instant().plus(Duration.ofHours(24)));
    }

    // ---------------------------------------------------------------------------------------------
    // El servicio de push falso y los dispositivos

    /** Un navegador suscrito: su endpoint en el servicio falso y sus claves (p256dh y auth). */
    private record Dispositivo(String endpoint, KeyPair claves, byte[] secreto) {

        Dispositivo(String nombre) {
            this("http://127.0.0.1:" + SERVICIO.puerto() + "/push/" + nombre + "-" + UUID.randomUUID(), parP256(), azar(16));
        }

        static Dispositivo en(String endpoint) {
            return new Dispositivo(endpoint, parP256(), azar(16));
        }

        String ruta() {
            return URI.create(endpoint).getPath();
        }

        String p256dh() {
            return CifradoPush.codificar(CifradoPush.crudo((ECPublicKey) claves.getPublic()));
        }

        String auth() {
            return CifradoPush.codificar(secreto);
        }
    }

    /** Lo que recibió el servicio falso, ya descifrado con las claves del dispositivo. */
    private record Recibido(Map<String, List<String>> cabeceras, Map<String, Object> mensaje) {

        String cabecera(String nombre) {
            return cabeceras.entrySet().stream()
                    .filter(e -> e.getKey().equalsIgnoreCase(nombre))
                    .map(e -> e.getValue().getFirst())
                    .findFirst()
                    .orElse(null);
        }
    }

    private record Peticion(String ruta, Map<String, List<String>> cabeceras, byte[] cuerpo) {
    }

    /** Un servicio de push en 127.0.0.1: guarda cada petición y responde 201, o lo que se le pida por ruta. */
    private static final class ServicioDePush {

        private final HttpServer servidor;
        private final LinkedBlockingQueue<Peticion> recibidas = new LinkedBlockingQueue<>();
        private final List<Peticion> apartadas = new ArrayList<>();
        private final Map<String, Integer> respuestas = new ConcurrentHashMap<>();
        private final Map<String, Duration> demoras = new ConcurrentHashMap<>();

        ServicioDePush() {
            try {
                servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            servidor.setExecutor(java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor());
            servidor.createContext("/push/", intercambio -> {
                String ruta = intercambio.getRequestURI().getPath();
                byte[] cuerpo = intercambio.getRequestBody().readAllBytes();
                Duration demora = demoras.get(ruta);
                if (demora != null) {
                    try {
                        Thread.sleep(demora);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                recibidas.add(new Peticion(ruta, Map.copyOf(intercambio.getRequestHeaders()), cuerpo));
                intercambio.sendResponseHeaders(respuestas.getOrDefault(ruta, 201), -1);
                intercambio.close();
            });
            servidor.start();
        }

        int puerto() {
            return servidor.getAddress().getPort();
        }

        synchronized void reiniciar() {
            recibidas.clear();
            apartadas.clear();
            respuestas.clear();
            demoras.clear();
        }

        void responder(Dispositivo dispositivo, int estado) {
            respuestas.put(dispositivo.ruta(), estado);
        }

        void demorar(Dispositivo dispositivo, Duration demora) {
            demoras.put(dispositivo.ruta(), demora);
        }

        /** El siguiente mensaje para ese dispositivo, descifrado. Falla si no llega a tiempo. */
        Recibido esperar(Dispositivo dispositivo, Duration limite) throws Exception {
            Peticion peticion = siguiente(dispositivo, limite);
            assertThat(peticion).as("un push para " + dispositivo.ruta()).isNotNull();
            String texto = DescifradoPush.descifrarTexto(
                    peticion.cuerpo(), (ECPrivateKey) dispositivo.claves().getPrivate(),
                    CifradoPush.decodificar(dispositivo.p256dh()), dispositivo.secreto());
            @SuppressWarnings("unchecked")
            Map<String, Object> mensaje = JSON.readValue(texto, Map.class);
            return new Recibido(peticion.cabeceras(), mensaje);
        }

        /** Ningún mensaje para ese dispositivo en ese rato (ni antes). */
        void nadaPara(Dispositivo dispositivo, Duration rato) throws Exception {
            assertThat(siguiente(dispositivo, rato)).as("ningún push para " + dispositivo.ruta()).isNull();
        }

        /** Descarta lo que haya llegado para ese dispositivo. */
        void vaciar(Dispositivo dispositivo) throws Exception {
            Thread.sleep(UN_RATO.toMillis());
            while (siguiente(dispositivo, Duration.ZERO) != null) {
                // descartado
            }
        }

        private synchronized Peticion siguiente(Dispositivo dispositivo, Duration limite) throws InterruptedException {
            for (int i = 0; i < apartadas.size(); i++) {
                if (apartadas.get(i).ruta().equals(dispositivo.ruta())) {
                    return apartadas.remove(i);
                }
            }
            long hasta = System.nanoTime() + limite.toNanos();
            while (true) {
                long falta = hasta - System.nanoTime();
                Peticion p = falta > 0 ? recibidas.poll(falta, TimeUnit.NANOSECONDS) : recibidas.poll();
                if (p == null) {
                    return null;
                }
                if (p.ruta().equals(dispositivo.ruta())) {
                    return p;
                }
                apartadas.add(p);
            }
        }

        void apagar() {
            servidor.stop(0);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Ayudas

    private static KeyPair parP256() {
        try {
            KeyPairGenerator generador = KeyPairGenerator.getInstance("EC");
            generador.initialize(new ECGenParameterSpec("secp256r1"));
            return generador.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] escalar(ECPrivateKey clave) {
        byte[] d = clave.getS().toByteArray();
        byte[] d32 = new byte[32];
        int largo = Math.min(d.length, 32);
        System.arraycopy(d, d.length - largo, d32, 32 - largo, largo);
        return d32;
    }

    private static byte[] azar(int bytes) {
        byte[] resultado = new byte[bytes];
        new SecureRandom().nextBytes(resultado);
        return resultado;
    }

    private static int puertoCerrado() throws Exception {
        try (var socket = new java.net.ServerSocket(0, 0, java.net.InetAddress.getByName("127.0.0.1"))) {
            return socket.getLocalPort();
        }
    }

    private void esperarHasta(java.util.function.BooleanSupplier condicion) throws InterruptedException {
        long hasta = System.nanoTime() + PRONTO.toNanos();
        while (!condicion.getAsBoolean()) {
            assertThat(System.nanoTime()).as("la condición no se cumplió a tiempo").isLessThan(hasta);
            Thread.sleep(50);
        }
    }

    private static String cuerpo(String endpoint, String p256dh, String auth) {
        return """
                {"endpoint": "%s", "expirationTime": null, "keys": {"p256dh": "%s", "auth": "%s"}}
                """.formatted(endpoint, p256dh, auth);
    }

    private static String endpoint(Dispositivo dispositivo) {
        return "{\"endpoint\": \"" + dispositivo.endpoint() + "\"}";
    }

    private int suscribir(String cookie, Dispositivo dispositivo) throws Exception {
        int estado = put("/api/personal/push", cookie, cuerpo(dispositivo.endpoint(), dispositivo.p256dh(), dispositivo.auth()));
        assertThat(estado).as("activar las notificaciones").isEqualTo(204);
        return estado;
    }

    private String duenoDe(Dispositivo dispositivo) {
        return jdbc.queryForObject(
                "select u.correo from suscripcion_push s join usuario u on u.id = s.id_usuario where s.endpoint = ?",
                String.class, dispositivo.endpoint());
    }

    private int numeroDe(String tokenMesa) {
        return jdbc.queryForObject("select numero from mesa where token = ?", Integer.class, tokenMesa);
    }

    /** El mesero confirma a esa persona de la mesa 1 y devuelve su id. */
    private long confirmar(String cookieMesero, String nombre) throws Exception {
        long id = jdbc.queryForObject("select id from comensal where nombre = ? and retirado_en is null", Long.class, nombre);
        long sesion = jdbc.queryForObject("select id_sesion from comensal where id = ?", Long.class, id);
        assertThat(post("/api/personal/sesiones/%d/confirmar".formatted(sesion), cookieMesero,
                "{\"comensales\": [" + id + "], \"revisado\": true}")).as("confirmar a " + nombre).isEqualTo(200);
        return id;
    }

    private void pedir(String cookieComensal, String producto) throws Exception {
        long idProducto = jdbc.queryForObject(
                "select p.id from producto p join negocio n on n.id = p.id_negocio where p.nombre = ? and n.slug = 'cafe-la-ceiba'",
                Long.class, producto);
        assertThat(post("/api/comensal/carrito", cookieComensal, "{\"idProducto\": %d, \"cantidad\": 1}".formatted(idProducto))).isEqualTo(200);
        assertThat(post("/api/comensal/pedidos", cookieComensal, "")).isEqualTo(200);
    }

    private String crearMesero() {
        String correo = "mesero-" + UUID.randomUUID() + "@prueba.example";
        jdbc.update("""
                insert into usuario (id_negocio, nombre, correo, hash_contrasena, rol)
                values ((select id from negocio where slug = 'cafe-la-ceiba'), 'Otro mesero', ?, ?, 'MESERO')
                """, correo, encoder.encode(CONTRASENA));
        return correo;
    }

    private String meseroDeOtroNegocio() {
        long idNegocio = new DatosDePrueba(jdbc).negocio();
        String correo = "mesero-" + UUID.randomUUID() + "@prueba.example";
        jdbc.update("""
                insert into usuario (id_negocio, nombre, correo, hash_contrasena, rol)
                values (?, 'Mesero de otro negocio', ?, ?, 'MESERO')
                """, idNegocio, correo, encoder.encode(CONTRASENA));
        return correo;
    }

    private URI url(String ruta) {
        return URI.create("http://localhost:" + puerto + ruta);
    }

    private String unirse(String tokenMesa, String nombre) throws Exception {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(url("/api/mesas/" + tokenMesa + "/comensales"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"nombre\": \"" + nombre + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(r.statusCode()).as("entrar a la mesa").isEqualTo(200);
        return cookie(r, CookiesComensal.NOMBRE);
    }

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

    private HttpResponse<String> get(String ruta, String cookie) throws Exception {
        HttpRequest.Builder peticion = HttpRequest.newBuilder(url(ruta)).GET();
        if (cookie != null) {
            peticion.header("Cookie", cookie);
        }
        return http.send(peticion.build(), HttpResponse.BodyHandlers.ofString());
    }

    private int post(String ruta, String cookie, String cuerpo) throws Exception {
        return enviar("POST", ruta, cookie, cuerpo);
    }

    private int put(String ruta, String cookie, String cuerpo) throws Exception {
        return enviar("PUT", ruta, cookie, cuerpo);
    }

    private int delete(String ruta, String cookie, String cuerpo) throws Exception {
        return enviar("DELETE", ruta, cookie, cuerpo);
    }

    private int enviar(String metodo, String ruta, String cookie, String cuerpo) throws Exception {
        HttpRequest.Builder peticion = HttpRequest.newBuilder(url(ruta)).header("Cookie", cookie);
        if (!cuerpo.isEmpty()) {
            peticion.header("Content-Type", "application/json");
        }
        return http.send(peticion.method(metodo, HttpRequest.BodyPublishers.ofString(cuerpo)).build(), HttpResponse.BodyHandlers.discarding())
                .statusCode();
    }

    private static String cookie(HttpResponse<?> respuesta, String nombre) {
        return respuesta.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith(nombre + "="))
                .map(c -> c.substring(0, c.indexOf(';')))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Falta la cookie " + nombre));
    }
}
