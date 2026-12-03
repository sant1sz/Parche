package com.sant1sz.parche.service;

import com.sant1sz.parche.config.ComensalActual;
import com.sant1sz.parche.config.PropiedadesSeguridad;
import com.sant1sz.parche.config.PropiedadesTiempoReal;
import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.exception.DemasiadasConexionesException;
import com.sant1sz.parche.model.Rol;
import com.sant1sz.parche.model.Usuario;
import com.sant1sz.parche.repository.UsuarioRepository;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Tiempo real con Server-Sent Events. Cada conexión pertenece a un comensal (recibe lo de su mesa)
 * o a una persona del personal (recibe lo de las mesas de su negocio). La mesa y el negocio salen
 * siempre de la sesión autenticada, nunca de la petición.
 *
 * <p>Los eventos solo avisan que algo cambió; la web vuelve a pedir el estado con los GET de siempre:
 * <ul>
 *   <li>{@value #EVENTO_MESA}: cambió algo en la mesa del comensal;</li>
 *   <li>{@value #EVENTO_MESAS}: cambió una mesa del negocio (para el personal), con su {@code idSesion};</li>
 *   <li>{@value #EVENTO_PEDIDOS}: cambió lo que ve la cocina del negocio;</li>
 *   <li>{@value #EVENTO_FIN}: el lugar o la sesión terminó; la conexión se cierra enseguida;</li>
 *   <li>{@value #EVENTO_RECONECTAR}: la conexión se cierra a propósito y la web debe abrir otra ya
 *       (al personal, a la mitad de la vida de su token, para que la reconexión renueve la cookie).</li>
 * </ul>
 *
 * <p>Ninguna conexión ocupa una conexión a la base mientras está abierta: la suscripción solo usa la
 * base al autenticar (y termina), y el latido la usa un momento para revalidar a todas a la vez.
 *
 * <p>Escritura: cada conexión tiene su propia cola, que vacía un hilo virtual. Los mensajes de una
 * conexión salen en orden, y una conexión lenta (un celular que perdió la señal a mitad de envío) solo
 * se frena a sí misma, nunca a las demás. Si su cola se llena, es que no lee: se descarta.
 */
@Service
public class TiempoRealService implements DisposableBean {

    public static final String EVENTO_CONECTADA = "conectada";
    public static final String EVENTO_MESA = "mesa";
    public static final String EVENTO_MESAS = "mesas";
    public static final String EVENTO_PEDIDOS = "pedidos";
    public static final String EVENTO_FIN = "fin";
    public static final String EVENTO_RECONECTAR = "reconectar";

    /** Mensajes esperando en la cola de una conexión: más que esto, y la conexión no está leyendo. */
    static final int MAXIMO_EN_COLA = 32;

    private static final Logger log = LoggerFactory.getLogger(TiempoRealService.class);
    private static final Set<Rol> ROLES_PERSONAL = EnumSet.of(Rol.MESERO, Rol.DUENO);
    private static final Set<Rol> ROLES_COCINA = EnumSet.of(Rol.COCINA, Rol.DUENO);

    /** A quién pertenece una conexión. */
    private sealed interface Destino {
        Long idNegocio();
    }

    private record DeComensal(Long idNegocio, Long idSesion, Long idComensal) implements Destino {
    }

    private record DePersonal(Long idNegocio, Long idUsuario) implements Destino {
    }

    /** La pantalla de la cocina (cocina o dueño). */
    private record DeCocina(Long idNegocio, Long idUsuario) implements Destino {
    }

    /** Una conexión abierta y su cola de escritura. {@code reconectarEn}: cuándo se le pide abrir otra. */
    private static final class Conexion {
        final SseEmitter emisor;
        final Destino destino;
        final Instant reconectarEn;
        final long orden;
        final Queue<Runnable> cola = new ConcurrentLinkedQueue<>();
        final AtomicInteger enCola = new AtomicInteger();
        final AtomicBoolean escribiendo = new AtomicBoolean();

        Conexion(SseEmitter emisor, Destino destino, Instant reconectarEn, long orden) {
            this.emisor = emisor;
            this.destino = destino;
            this.reconectarEn = reconectarEn;
            this.orden = orden;
        }
    }

    private final PropiedadesTiempoReal propiedades;
    private final PropiedadesSeguridad seguridad;
    private final MesaService mesas;
    private final UsuarioRepository usuarios;
    private final Clock reloj;
    private final Set<Conexion> conexiones = ConcurrentHashMap.newKeySet();
    private final AtomicLong contador = new AtomicLong();
    private final ExecutorService escritores = Executors.newVirtualThreadPerTaskExecutor();
    private final ScheduledExecutorService latidos =
            Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("parche-tiempo-real-latido").daemon().factory());

    public TiempoRealService(
            PropiedadesTiempoReal propiedades,
            PropiedadesSeguridad seguridad,
            MesaService mesas,
            UsuarioRepository usuarios,
            Clock reloj) {
        this.propiedades = propiedades;
        this.seguridad = seguridad;
        this.mesas = mesas;
        this.usuarios = usuarios;
        this.reloj = reloj;
        long cada = propiedades.latido().toMillis();
        latidos.scheduleAtFixedRate(this::latido, cada, cada, TimeUnit.MILLISECONDS);
    }

    // ---------------------------------------------------------------------------------------------
    // Conectarse

    /** Conexión de un comensal: recibe los avisos de su mesa. */
    public SseEmitter conectarComensal(ComensalActual comensal) {
        Instant ahora = reloj.instant();
        Destino destino = new DeComensal(comensal.idNegocio(), comensal.idSesion(), comensal.idComensal());
        return abrir(destino, ahora, ahora.plus(propiedades.duracionMaxima()), propiedades.maximoPorComensal());
    }

    /**
     * Conexión del personal: recibe los avisos de las mesas de su negocio. Se cierra a la mitad de la
     * vida del token, para que la reconexión pase por el filtro de renovación y renueve la cookie como
     * cualquier petición: quien solo mira la pantalla no termina en el ingreso.
     */
    public SseEmitter conectarPersonal(UsuarioAutenticado usuario, Jwt token) {
        Instant ahora = reloj.instant();
        Instant reconectar = mitadDeVida(token, ahora);
        Instant maximo = ahora.plus(propiedades.duracionMaxima());
        Destino destino = new DePersonal(usuario.idNegocio(), usuario.id());
        return abrir(destino, ahora, reconectar.isBefore(maximo) ? reconectar : maximo, propiedades.maximoPorUsuario());
    }

    /** Conexión de la pantalla de cocina: recibe los avisos de la cocina de su negocio. Renueva como el personal. */
    public SseEmitter conectarCocina(UsuarioAutenticado usuario, Jwt token) {
        Instant ahora = reloj.instant();
        Instant reconectar = mitadDeVida(token, ahora);
        Instant maximo = ahora.plus(propiedades.duracionMaxima());
        Destino destino = new DeCocina(usuario.idNegocio(), usuario.id());
        return abrir(destino, ahora, reconectar.isBefore(maximo) ? reconectar : maximo, propiedades.maximoPorUsuario());
    }

    /** Conexiones abiertas en este momento (para las pruebas). */
    public int abiertas() {
        return conexiones.size();
    }

    /**
     * La mitad de la vida del token. Si ya pasó, esta misma petición recibió un token nuevo
     * (FiltroRenovacion), así que cuenta la mitad de la vida de ese token nuevo.
     */
    private Instant mitadDeVida(Jwt token, Instant ahora) {
        Duration mitadDeUnoNuevo = seguridad.jwtDuracion().dividedBy(2);
        Instant emitido = token.getIssuedAt();
        Instant vence = token.getExpiresAt();
        if (emitido == null || vence == null) {
            return ahora.plus(mitadDeUnoNuevo);
        }
        Instant mitad = emitido.plus(Duration.between(emitido, vence).dividedBy(2));
        return mitad.isAfter(ahora) ? mitad : ahora.plus(mitadDeUnoNuevo);
    }

    /**
     * Si la persona ya tiene el máximo de conexiones, la nueva reemplaza a la más vieja: una pestaña que
     * se recarga o vuelve del segundo plano deja atrás conexiones muertas que el servidor solo descubre
     * en el siguiente latido, y no deben dejarla sin tiempo real. El tope del servidor sí responde 429.
     */
    private synchronized SseEmitter abrir(Destino destino, Instant ahora, Instant reconectarEn, int maximoPropio) {
        List<Conexion> propias = conexiones.stream()
                .filter(c -> c.destino.equals(destino))
                .sorted(Comparator.comparingLong(c -> c.orden))
                .toList();
        for (int i = 0; i <= propias.size() - maximoPropio; i++) {
            cerrar(propias.get(i));
        }
        if (conexiones.size() >= propiedades.maximoTotal()) {
            throw new DemasiadasConexionesException(propiedades.latido());
        }
        // Si el latido no alcanzara a cerrarla a tiempo, el servidor la corta igual un poco después.
        Duration vida = Duration.between(ahora, reconectarEn).plus(propiedades.latido().multipliedBy(3));
        SseEmitter emisor = new SseEmitter(vida.toMillis());
        Conexion conexion = new Conexion(emisor, destino, reconectarEn, contador.incrementAndGet());
        emisor.onCompletion(() -> conexiones.remove(conexion));
        emisor.onTimeout(() -> cerrar(conexion));
        emisor.onError(error -> conexiones.remove(conexion));
        conexiones.add(conexion);
        enviar(conexion, EVENTO_CONECTADA, Map.of());
        return emisor;
    }

    // ---------------------------------------------------------------------------------------------
    // Avisos

    /** Después del commit de la transacción que lo publicó (o enseguida, si no había transacción). */
    @TransactionalEventListener(fallbackExecution = true)
    public void alAviso(AvisoTiempoReal aviso) {
        // Solo pone mensajes en las colas: no escribe ni espera a nadie.
        Predicate<Conexion> deLaMesa = c -> c.destino instanceof DeComensal d
                && d.idSesion().equals(aviso.idSesion())
                && d.idNegocio().equals(aviso.idNegocio());
        Predicate<Conexion> delPersonal = c -> c.destino instanceof DePersonal p && p.idNegocio().equals(aviso.idNegocio());
        Predicate<Conexion> deLaCocina = c -> c.destino instanceof DeCocina k && k.idNegocio().equals(aviso.idNegocio());
        Map<String, Long> mesa = Map.of("idSesion", aviso.idSesion());
        switch (aviso) {
            case AvisoTiempoReal.CambioEnCocina cocina -> cadaUna(deLaCocina, c -> enviar(c, EVENTO_PEDIDOS, Map.of()));
            case AvisoTiempoReal.CambioEnMesa cambio -> {
                cadaUna(deLaMesa, c -> enviar(c, EVENTO_MESA, Map.of()));
                cadaUna(delPersonal, c -> enviar(c, EVENTO_MESAS, mesa));
            }
            case AvisoTiempoReal.LugarTerminado lugar -> cadaUna(
                    deLaMesa.and(c -> ((DeComensal) c.destino).idComensal().equals(lugar.idComensal())),
                    c -> terminar(c, EVENTO_FIN));
            case AvisoTiempoReal.MesaTerminada terminada -> {
                cadaUna(deLaMesa, c -> terminar(c, EVENTO_FIN));
                cadaUna(delPersonal, c -> enviar(c, EVENTO_MESAS, mesa));
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Latido (en su propio hilo: sus consultas no demoran los avisos)

    /**
     * Mantiene vivas las conexiones (un comentario que la web ignora) y las revalida: corta las de quien
     * ya no tiene lugar o sesión, y pide reconectar a las que llegaron a su hora.
     */
    private void latido() {
        try {
            List<Conexion> todas = List.copyOf(conexiones);
            if (todas.isEmpty()) {
                return;
            }
            Instant ahora = reloj.instant();
            Predicate<Conexion> vigente = revalidar(todas);
            for (Conexion conexion : todas) {
                if (!vigente.test(conexion)) {
                    terminar(conexion, EVENTO_FIN);
                } else if (!ahora.isBefore(conexion.reconectarEn)) {
                    terminar(conexion, EVENTO_RECONECTAR);
                } else {
                    encolar(conexion, () -> escribir(conexion, SseEmitter.event().comment("")));
                }
            }
        } catch (RuntimeException e) {
            log.warn("Falló el latido del tiempo real", e);
        }
    }

    /**
     * Quién sigue teniendo derecho a su conexión, con las mismas reglas que cada petición: el comensal
     * no fue retirado y su sesión sigue vigente; la persona del personal sigue activa, con un rol que
     * ve las mesas, en el mismo negocio. Unas pocas consultas en total, sin importar cuántas conexiones
     * haya. Si la base no responde, no se corta a nadie por eso.
     */
    private Predicate<Conexion> revalidar(List<Conexion> todas) {
        try {
            Set<Long> comensales = mesas.lugaresVigentes(todas.stream()
                    .map(c -> c.destino)
                    .filter(DeComensal.class::isInstance)
                    .map(d -> ((DeComensal) d).idComensal())
                    .collect(Collectors.toSet()));
            Set<Long> idsUsuarios = todas.stream()
                    .map(c -> switch (c.destino) {
                        case DePersonal p -> p.idUsuario();
                        case DeCocina k -> k.idUsuario();
                        case DeComensal d -> null;
                    })
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            Map<Long, Usuario> activos = idsUsuarios.isEmpty()
                    ? Map.of()
                    : usuarios.buscarActivos(idsUsuarios).stream().collect(Collectors.toMap(Usuario::getId, u -> u));
            return c -> switch (c.destino) {
                case DeComensal d -> comensales.contains(d.idComensal());
                case DePersonal p -> puede(activos.get(p.idUsuario()), p.idNegocio(), ROLES_PERSONAL);
                case DeCocina k -> puede(activos.get(k.idUsuario()), k.idNegocio(), ROLES_COCINA);
            };
        } catch (RuntimeException e) {
            log.warn("No se pudieron revalidar las conexiones de tiempo real", e);
            return c -> true;
        }
    }

    /** Sigue activa, en el mismo negocio y con un rol que ve ese canal. */
    private static boolean puede(Usuario usuario, Long idNegocio, Set<Rol> roles) {
        return usuario != null && roles.contains(usuario.getRol()) && idNegocio.equals(usuario.getNegocio().getId());
    }

    // ---------------------------------------------------------------------------------------------
    // Colas de escritura

    private void cadaUna(Predicate<Conexion> filtro, Consumer<Conexion> accion) {
        List.copyOf(conexiones).stream().filter(filtro).forEach(accion);
    }

    private void enviar(Conexion conexion, String evento, Object datos) {
        encolar(conexion, () -> escribir(conexion, SseEmitter.event().name(evento).data(datos)));
    }

    /** Avisa por qué se cierra y la cierra. Deja de contar como abierta desde ya. */
    private void terminar(Conexion conexion, String evento) {
        conexiones.remove(conexion);
        encolar(conexion, () -> {
            escribir(conexion, SseEmitter.event().name(evento).data(Map.of()));
            completar(conexion);
        });
    }

    /** La cierra sin aviso (reemplazada por una más nueva o vencida). */
    private void cerrar(Conexion conexion) {
        conexiones.remove(conexion);
        encolar(conexion, () -> completar(conexion));
    }

    private void encolar(Conexion conexion, Runnable escritura) {
        if (conexion.enCola.incrementAndGet() > MAXIMO_EN_COLA) {
            // No está leyendo: fuera, sin esperar a que se destrabe.
            conexion.enCola.decrementAndGet();
            conexiones.remove(conexion);
            completar(conexion);
            return;
        }
        conexion.cola.add(escritura);
        vaciar(conexion);
    }

    /** Un solo hilo virtual a la vez por conexión: sus mensajes salen en orden. */
    private void vaciar(Conexion conexion) {
        if (!conexion.escribiendo.compareAndSet(false, true)) {
            return;
        }
        try {
            escritores.execute(() -> {
                try {
                    Runnable escritura;
                    while ((escritura = conexion.cola.poll()) != null) {
                        conexion.enCola.decrementAndGet();
                        escritura.run();
                    }
                } finally {
                    conexion.escribiendo.set(false);
                    if (!conexion.cola.isEmpty()) {
                        vaciar(conexion);
                    }
                }
            });
        } catch (RejectedExecutionException apagando) {
            conexion.escribiendo.set(false);
        }
    }

    private void escribir(Conexion conexion, SseEmitter.SseEventBuilder mensaje) {
        try {
            conexion.emisor.send(mensaje);
        } catch (IOException | IllegalStateException e) {
            conexiones.remove(conexion);
            completar(conexion);
        }
    }

    private static void completar(Conexion conexion) {
        try {
            conexion.emisor.complete();
        } catch (RuntimeException yaCerrada) {
            // La conexión ya se había cerrado del otro lado.
        }
    }

    @Override
    public void destroy() {
        latidos.shutdownNow();
        List.copyOf(conexiones).forEach(c -> {
            conexiones.remove(c);
            completar(c);
        });
        escritores.shutdownNow();
    }
}
