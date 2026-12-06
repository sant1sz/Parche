package com.sant1sz.parche.service;

import com.sant1sz.parche.config.PropiedadesPush;
import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.ClavePushResponse;
import com.sant1sz.parche.dto.SuscripcionPushRequest;
import com.sant1sz.parche.exception.ConflictoException;
import com.sant1sz.parche.exception.DatoInvalidoException;
import com.sant1sz.parche.model.Mesa;
import com.sant1sz.parche.model.SesionMesa;
import com.sant1sz.parche.model.SuscripcionPush;
import com.sant1sz.parche.repository.MesaRepository;
import com.sant1sz.parche.repository.SesionMesaRepository;
import com.sant1sz.parche.repository.SuscripcionPushRepository;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Notificaciones push del personal (Web Push): guarda los dispositivos que las activaron y les envía
 * los {@link AvisoPush} que publican los servicios.
 *
 * <ul>
 *   <li><b>Nada se rompe por el push.</b> Los avisos salen después del commit, en un grupo de
 *       {@code parche.push.hilos} hilos con una cola acotada: la acción que los causó ya respondió. Un
 *       servicio de push lento espera {@code parche.push.espera} como mucho; uno caído, o una cola
 *       llena, solo deja un registro.</li>
 *   <li><b>Solo servicios de push conocidos</b> ({@code parche.push.servicios-permitidos}): el servidor
 *       nunca le hace una petición a una dirección elegida por otro (SSRF). Se revisa al guardar y otra
 *       vez al enviar, y no se siguen redirecciones.</li>
 *   <li><b>Lo que ya no sirve se borra:</b> al salir de la app (la web lo pide), cuando el servicio de
 *       push responde 404 o 410, a los 30 días sin verse y cuando el usuario o su negocio ya no están
 *       activos.</li>
 *   <li><b>En los registros va solo el host</b> del servicio de push, nunca el endpoint completo:
 *       el endpoint es lo único que hace falta para enviarle mensajes a ese dispositivo.</li>
 * </ul>
 */
@Service
public class PushService implements DisposableBean {

    /** "Alguien espera confirmación" suena como mucho una vez por minuto por mesa. */
    static final Duration POR_CONFIRMAR_CADA = Duration.ofMinutes(1);

    private static final Logger log = LoggerFactory.getLogger(PushService.class);

    private final PropiedadesPush propiedades;
    private final FirmaVapid vapid;
    private final SuscripcionPushRepository suscripciones;
    private final SesionMesaRepository sesiones;
    private final MesaRepository mesas;
    private final TransactionTemplate transaccion;
    private final JsonMapper json;
    private final Clock reloj;
    private final HttpClient http;
    private final ThreadPoolExecutor envios;
    private final Map<Long, Instant> ultimoPorConfirmar = new ConcurrentHashMap<>();

    public PushService(
            PropiedadesPush propiedades,
            FirmaVapid vapid,
            SuscripcionPushRepository suscripciones,
            SesionMesaRepository sesiones,
            MesaRepository mesas,
            PlatformTransactionManager transacciones,
            JsonMapper json,
            Clock reloj) {
        this.propiedades = propiedades;
        this.vapid = vapid;
        this.suscripciones = suscripciones;
        this.sesiones = sesiones;
        this.mesas = mesas;
        this.transaccion = new TransactionTemplate(transacciones);
        this.json = json;
        this.reloj = reloj;
        this.http = HttpClient.newBuilder()
                .connectTimeout(propiedades.espera())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        this.envios = new ThreadPoolExecutor(
                propiedades.hilos(), propiedades.hilos(), 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(propiedades.cola()),
                Thread.ofPlatform().name("parche-push-", 1).daemon().factory(),
                (tarea, grupo) -> log.warn("Push: la cola de envíos está llena; se descarta un aviso."));
    }

    // ---------------------------------------------------------------------------------------------
    // Dispositivos

    public ClavePushResponse clave() {
        return new ClavePushResponse(vapid.habilitada() ? vapid.clavePublica() : null);
    }

    /** Guarda o renueva la suscripción de este dispositivo (la web la envía cada vez que se abre). */
    @Transactional
    public void guardar(UsuarioAutenticado usuario, SuscripcionPushRequest solicitud) {
        exigirHabilitado();
        URI endpoint = validarEndpoint(solicitud.endpoint());
        String p256dh = solicitud.keys().p256dh().strip();
        String auth = solicitud.keys().auth().strip();
        try {
            CifradoPush.clavePublica(CifradoPush.decodificar(p256dh));
        } catch (IllegalArgumentException e) {
            throw new DatoInvalidoException("keys.p256dh", "La clave del dispositivo no es válida.");
        }
        try {
            if (CifradoPush.decodificar(auth).length != 16) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException e) {
            throw new DatoInvalidoException("keys.auth", "El secreto del dispositivo no es válido.");
        }
        suscripciones.guardar(usuario.idNegocio(), usuario.id(), endpoint.toString(), p256dh, auth, reloj.instant());
        suscripciones.recortar(usuario.id(), propiedades.maximoPorUsuario());
    }

    /** Este dispositivo deja de recibir notificaciones. Solo borra las de la misma persona. */
    @Transactional
    public void borrar(UsuarioAutenticado usuario, String endpoint) {
        suscripciones.borrarDe(usuario.id(), endpoint.strip());
    }

    /** "Probar": una notificación a este dispositivo, para ver cómo llega. */
    public void probar(UsuarioAutenticado usuario, String endpoint) {
        exigirHabilitado();
        Instant ahora = reloj.instant();
        SuscripcionPush suscripcion = suscripciones.findByIdUsuarioAndVistaEnAfter(usuario.id(), ahora.minus(propiedades.vigencia()))
                .stream()
                .filter(s -> s.getEndpoint().equals(endpoint.strip()))
                .findFirst()
                .orElseThrow(() -> new ConflictoException("SIN_NOTIFICACIONES",
                        "Las notificaciones no están activas en este dispositivo. Actívalas otra vez."));
        Mensaje prueba = new Mensaje("Parche", "Así te llegan los avisos.", "prueba", "/personal", true, Duration.ofMinutes(5));
        encolar(() -> enviar(suscripcion, prueba).join());
    }

    // ---------------------------------------------------------------------------------------------
    // Avisos

    /**
     * Después del commit de la acción: decide si el aviso va y lo deja en la cola. Lo demás (a quién,
     * cifrar y enviar) pasa en los hilos del push. Nunca lanza: la acción ya terminó bien.
     */
    @TransactionalEventListener
    public void alConfirmarse(AvisoPush aviso) {
        try {
            if (!vapid.habilitada() || !toca(aviso)) {
                return;
            }
            encolar(() -> enviarAviso(aviso));
        } catch (RuntimeException e) {
            log.warn("Push: no se pudo encolar un aviso {}: {}", aviso.tipo(), e.toString());
        }
    }

    /** "Alguien espera confirmación": una vez por minuto por mesa, aunque entren cinco seguidos. */
    private boolean toca(AvisoPush aviso) {
        if (aviso.tipo() != AvisoPush.Tipo.POR_CONFIRMAR) {
            return true;
        }
        Instant ahora = reloj.instant();
        if (ultimoPorConfirmar.size() > 1000) {
            ultimoPorConfirmar.values().removeIf(cuando -> cuando.plus(POR_CONFIRMAR_CADA).isBefore(ahora));
        }
        boolean[] toca = {false};
        ultimoPorConfirmar.compute(aviso.idSesion(), (sesion, ultimo) -> {
            if (ultimo != null && ultimo.plus(POR_CONFIRMAR_CADA).isAfter(ahora)) {
                return ultimo;
            }
            toca[0] = true;
            return ahora;
        });
        return toca[0];
    }

    private void enviarAviso(AvisoPush aviso) {
        Instant ahora = reloj.instant();
        Instant desde = ahora.minus(propiedades.vigencia());
        Optional<Integer> numero = numeroDeMesa(aviso);
        if (numero.isEmpty()) {
            return;
        }
        List<SuscripcionPush> destinos = transaccion.execute(estado -> {
            suscripciones.borrarVencidas(aviso.idNegocio(), desde);
            return suscripciones.paraEnviar(aviso.idNegocio(), aviso.tipo().roles(), desde);
        });
        AvisoPush.Tipo tipo = aviso.tipo();
        Mensaje mensaje = new Mensaje(
                "Mesa " + numero.get(), tipo.texto(), tipo.etiqueta(numero.get()), tipo.abrir(), tipo.urgente(), tipo.vida());
        // A todos a la vez: un dispositivo cuyo servicio no responde no demora a los demás.
        CompletableFuture.allOf((destinos == null ? List.<SuscripcionPush>of() : destinos).stream()
                        .map(suscripcion -> enviar(suscripcion, mensaje))
                        .toArray(CompletableFuture[]::new))
                .join();
    }

    /** El número de la mesa del aviso, si la sesión es de ese negocio. */
    private Optional<Integer> numeroDeMesa(AvisoPush aviso) {
        return sesiones.findByIdAndIdNegocio(aviso.idSesion(), aviso.idNegocio())
                .map(SesionMesa::getIdMesa)
                .flatMap(mesas::findById)
                .map(Mesa::getNumero)
                .map(Number::intValue);
    }

    // ---------------------------------------------------------------------------------------------
    // Envío

    /** Lo que ve la persona y cómo lo entrega el servicio de push. */
    record Mensaje(String titulo, String cuerpo, String etiqueta, String abrir, boolean urgente, Duration vida) {
    }

    private void encolar(Runnable tarea) {
        envios.execute(() -> {
            try {
                tarea.run();
            } catch (RuntimeException e) {
                log.warn("Push: falló un envío: {}", e.toString());
            }
        });
    }

    /**
     * Un mensaje a un dispositivo. Termina cuando el servicio de push responde o pasa la espera; nunca
     * falla: los errores se registran (con el host) y no se reintentan.
     */
    CompletableFuture<Void> enviar(SuscripcionPush suscripcion, Mensaje mensaje) {
        URI endpoint = URI.create(suscripcion.getEndpoint());
        String host = endpoint.getHost();
        if (!permitido(endpoint)) {
            // La lista cambió desde que se guardó: ya no se le envía nada.
            suscripciones.deleteById(suscripcion.getId());
            log.warn("Push: {} ya no está entre los servicios permitidos; se borra la suscripción.", host);
            return CompletableFuture.completedFuture(null);
        }
        HttpRequest peticion;
        try {
            Map<String, Object> contenido = new LinkedHashMap<>();
            contenido.put("titulo", mensaje.titulo());
            contenido.put("cuerpo", mensaje.cuerpo());
            contenido.put("etiqueta", mensaje.etiqueta());
            contenido.put("abrir", mensaje.abrir());
            byte[] cuerpo = CifradoPush.cifrar(
                    CifradoPush.decodificar(suscripcion.getP256dh()),
                    CifradoPush.decodificar(suscripcion.getAuth()),
                    json.writeValueAsString(contenido).getBytes(StandardCharsets.UTF_8));
            peticion = HttpRequest.newBuilder(endpoint)
                    .timeout(propiedades.espera())
                    .header("TTL", Long.toString(mensaje.vida().toSeconds()))
                    .header("Urgency", mensaje.urgente() ? "high" : "normal")
                    // Si el celular está apagado, el servicio de push guarda solo el último de cada tema.
                    .header("Topic", mensaje.etiqueta())
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("Authorization", vapid.autorizacion(audiencia(endpoint), reloj.instant()))
                    .POST(HttpRequest.BodyPublishers.ofByteArray(cuerpo))
                    .build();
        } catch (RuntimeException e) {
            log.warn("Push: no se pudo preparar el mensaje para {}: {}", host, e.getClass().getSimpleName());
            return CompletableFuture.completedFuture(null);
        }
        return http.sendAsync(peticion, HttpResponse.BodyHandlers.discarding())
                .thenAccept(respuesta -> {
                    int estado = respuesta.statusCode();
                    if (estado == 404 || estado == 410) {
                        // El dispositivo canceló la suscripción o el navegador la venció.
                        suscripciones.deleteById(suscripcion.getId());
                    } else if (estado >= 300) {
                        log.warn("Push: {} respondió {}.", host, estado);
                    }
                })
                .exceptionally(error -> {
                    Throwable causa = error.getCause() == null ? error : error.getCause();
                    log.warn("Push: no se pudo enviar a {}: {}", host, causa.getClass().getSimpleName());
                    return null;
                });
    }

    // ---------------------------------------------------------------------------------------------
    // Endpoints permitidos

    private URI validarEndpoint(String texto) {
        URI uri;
        try {
            uri = new URI(texto.strip());
        } catch (URISyntaxException e) {
            throw new DatoInvalidoException("endpoint", "La dirección de las notificaciones no es válida.");
        }
        if (!permitido(uri)) {
            throw new DatoInvalidoException("endpoint", "Ese servicio de notificaciones no está permitido.");
        }
        return uri;
    }

    /** https (o http en las pruebas), sin usuario ni contraseña, y con un host de la lista. */
    boolean permitido(URI uri) {
        String esquema = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (!uri.isAbsolute() || uri.getRawUserInfo() != null || uri.getRawFragment() != null || host.isEmpty()) {
            return false;
        }
        if (propiedades.soloHttps()) {
            if (!esquema.equals("https") || (uri.getPort() != -1 && uri.getPort() != 443)) {
                return false;
            }
        } else if (!esquema.equals("https") && !esquema.equals("http")) {
            return false;
        }
        for (String permitido : propiedades.serviciosPermitidos()) {
            String patron = permitido.strip().toLowerCase(Locale.ROOT);
            if (patron.startsWith("*.") ? host.endsWith(patron.substring(1)) : host.equals(patron)) {
                return true;
            }
        }
        return false;
    }

    /** El origen del servicio de push: la audiencia del JWT de VAPID. */
    static String audiencia(URI endpoint) {
        String origen = endpoint.getScheme().toLowerCase(Locale.ROOT) + "://" + endpoint.getHost().toLowerCase(Locale.ROOT);
        return endpoint.getPort() == -1 ? origen : origen + ":" + endpoint.getPort();
    }

    private void exigirHabilitado() {
        if (!vapid.habilitada()) {
            throw new ConflictoException("PUSH_SIN_CONFIGURAR", "Las notificaciones no están configuradas en este servidor.");
        }
    }

    @Override
    public void destroy() {
        envios.shutdownNow();
    }
}
