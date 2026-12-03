package com.sant1sz.parche.service;

import com.sant1sz.parche.config.ComensalActual;
import com.sant1sz.parche.config.PropiedadesSeguridad;
import com.sant1sz.parche.config.PropiedadesTiempoReal;
import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.exception.DemasiadasConexionesException;
import com.sant1sz.parche.model.Rol;
import com.sant1sz.parche.repository.UsuarioRepository;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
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
 *   <li>{@value #EVENTO_FIN}: el lugar o la sesión terminó; la conexión se cierra enseguida;</li>
 *   <li>{@value #EVENTO_RECONECTAR}: la conexión se cierra a propósito y la web debe abrir otra ya
 *       (al personal, a la mitad de la vida de su token, para que la reconexión renueve la cookie).</li>
 * </ul>
 *
 * <p>Ninguna conexión ocupa una conexión a la base mientras está abierta: la suscripción solo usa la
 * base al autenticar (y termina), y el latido la usa un momento para revalidar a todos.
 *
 * <p>Todo lo que se escribe en las conexiones pasa por un solo hilo: dos envíos nunca se cruzan en la
 * misma conexión, y una conexión lenta no frena la petición que causó el aviso.
 */
@Service
public class TiempoRealService implements DisposableBean {

    public static final String EVENTO_CONECTADA = "conectada";
    public static final String EVENTO_MESA = "mesa";
    public static final String EVENTO_MESAS = "mesas";
    public static final String EVENTO_FIN = "fin";
    public static final String EVENTO_RECONECTAR = "reconectar";

    private static final Logger log = LoggerFactory.getLogger(TiempoRealService.class);
    private static final Set<Rol> ROLES_PERSONAL = EnumSet.of(Rol.MESERO, Rol.DUENO);

    /** A quién pertenece una conexión. */
    private sealed interface Destino {
        Long idNegocio();
    }

    private record DeComensal(Long idNegocio, Long idSesion, Long idComensal) implements Destino {
    }

    private record DePersonal(Long idNegocio, Long idUsuario) implements Destino {
    }

    /** {@code reconectarEn}: cuándo se le pide a la web que abra otra conexión. */
    private record Conexion(SseEmitter emisor, Destino destino, Instant reconectarEn) {
    }

    private final PropiedadesTiempoReal propiedades;
    private final PropiedadesSeguridad seguridad;
    private final MesaService mesas;
    private final UsuarioRepository usuarios;
    private final Clock reloj;
    private final Set<Conexion> conexiones = ConcurrentHashMap.newKeySet();
    private final ScheduledExecutorService hilo =
            Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("parche-tiempo-real").daemon().factory());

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
        hilo.scheduleAtFixedRate(this::latido, cada, cada, TimeUnit.MILLISECONDS);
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

    private synchronized SseEmitter abrir(Destino destino, Instant ahora, Instant reconectarEn, int maximoPropio) {
        long propias = conexiones.stream().filter(c -> c.destino().equals(destino)).count();
        if (propias >= maximoPropio || conexiones.size() >= propiedades.maximoTotal()) {
            throw new DemasiadasConexionesException();
        }
        // Si el latido no alcanzara a cerrarla a tiempo, el servidor la corta igual un poco después.
        Duration vida = Duration.between(ahora, reconectarEn).plus(propiedades.latido().multipliedBy(3));
        SseEmitter emisor = new SseEmitter(vida.toMillis());
        Conexion conexion = new Conexion(emisor, destino, reconectarEn);
        emisor.onCompletion(() -> conexiones.remove(conexion));
        emisor.onTimeout(() -> descartar(conexion));
        emisor.onError(error -> conexiones.remove(conexion));
        conexiones.add(conexion);
        hilo.execute(() -> enviar(conexion, EVENTO_CONECTADA, Map.of()));
        return emisor;
    }

    // ---------------------------------------------------------------------------------------------
    // Avisos

    /** Después del commit de la transacción que lo publicó (o enseguida, si no había transacción). */
    @TransactionalEventListener(fallbackExecution = true)
    public void alAviso(AvisoTiempoReal aviso) {
        hilo.execute(() -> repartir(aviso));
    }

    private void repartir(AvisoTiempoReal aviso) {
        Predicate<Conexion> deLaMesa = c -> c.destino() instanceof DeComensal d
                && d.idSesion().equals(aviso.idSesion())
                && d.idNegocio().equals(aviso.idNegocio());
        Predicate<Conexion> delPersonal = c -> c.destino() instanceof DePersonal p && p.idNegocio().equals(aviso.idNegocio());
        Map<String, Long> mesa = Map.of("idSesion", aviso.idSesion());
        switch (aviso) {
            case AvisoTiempoReal.CambioEnMesa cambio -> {
                enviarA(deLaMesa, EVENTO_MESA, Map.of());
                enviarA(delPersonal, EVENTO_MESAS, mesa);
            }
            case AvisoTiempoReal.LugarTerminado lugar -> terminarA(
                    deLaMesa.and(c -> ((DeComensal) c.destino()).idComensal().equals(lugar.idComensal())), EVENTO_FIN);
            case AvisoTiempoReal.MesaTerminada terminada -> {
                terminarA(deLaMesa, EVENTO_FIN);
                enviarA(delPersonal, EVENTO_MESAS, mesa);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Latido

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
                } else if (!ahora.isBefore(conexion.reconectarEn())) {
                    terminar(conexion, EVENTO_RECONECTAR);
                } else {
                    comentario(conexion);
                }
            }
        } catch (RuntimeException e) {
            log.warn("Falló el latido del tiempo real", e);
        }
    }

    /**
     * Quién sigue teniendo derecho a su conexión, con las mismas reglas que cada petición: el comensal
     * no fue retirado y su sesión sigue vigente; la persona del personal sigue activa, con un rol que
     * ve las mesas, en el mismo negocio. Si la base no responde, no se corta a nadie por eso.
     */
    private Predicate<Conexion> revalidar(List<Conexion> todas) {
        try {
            Set<Long> comensales = mesas.lugaresVigentes(todas.stream()
                    .map(Conexion::destino)
                    .filter(DeComensal.class::isInstance)
                    .map(d -> ((DeComensal) d).idComensal())
                    .collect(Collectors.toSet()));
            Map<Long, Long> personal = new HashMap<>();
            todas.stream()
                    .map(Conexion::destino)
                    .filter(DePersonal.class::isInstance)
                    .map(d -> ((DePersonal) d).idUsuario())
                    .distinct()
                    .forEach(id -> usuarios.buscarActivo(id)
                            .filter(u -> ROLES_PERSONAL.contains(u.getRol()))
                            .ifPresent(u -> personal.put(id, u.getNegocio().getId())));
            return c -> switch (c.destino()) {
                case DeComensal d -> comensales.contains(d.idComensal());
                case DePersonal p -> p.idNegocio().equals(personal.get(p.idUsuario()));
            };
        } catch (RuntimeException e) {
            log.warn("No se pudieron revalidar las conexiones de tiempo real", e);
            return c -> true;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Escribir en las conexiones (siempre desde el hilo de tiempo real)

    private void enviarA(Predicate<Conexion> filtro, String evento, Object datos) {
        List.copyOf(conexiones).stream().filter(filtro).forEach(c -> enviar(c, evento, datos));
    }

    private void terminarA(Predicate<Conexion> filtro, String evento) {
        List.copyOf(conexiones).stream().filter(filtro).forEach(c -> terminar(c, evento));
    }

    private void enviar(Conexion conexion, String evento, Object datos) {
        try {
            conexion.emisor().send(SseEmitter.event().name(evento).data(datos));
        } catch (IOException | IllegalStateException e) {
            descartar(conexion);
        }
    }

    private void comentario(Conexion conexion) {
        try {
            conexion.emisor().send(SseEmitter.event().comment(""));
        } catch (IOException | IllegalStateException e) {
            descartar(conexion);
        }
    }

    /** Avisa por qué se cierra y la cierra. */
    private void terminar(Conexion conexion, String evento) {
        enviar(conexion, evento, Map.of());
        descartar(conexion);
    }

    private void descartar(Conexion conexion) {
        conexiones.remove(conexion);
        try {
            conexion.emisor().complete();
        } catch (RuntimeException yaCerrada) {
            // La conexión ya se había cerrado del otro lado.
        }
    }

    @Override
    public void destroy() {
        hilo.shutdownNow();
        List.copyOf(conexiones).forEach(this::descartar);
    }
}
