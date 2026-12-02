package com.sant1sz.parche.service;

import com.sant1sz.parche.exception.DemasiadosIntentosException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Freno a la fuerza bruta en el ingreso del personal. En una ventana de 15 minutos cuenta los
 * intentos fallidos:
 *
 * <ul>
 *   <li><b>por correo y por IP (5):</b> frena a quien adivina la contraseña de una persona desde un
 *       lugar, sin bloquear a esa persona cuando ingresa desde otro (su tablet, su celular).</li>
 *   <li><b>por correo, sumando todas las IP (30):</b> frena un ataque repartido entre muchas IP. Es
 *       alto a propósito, para que bloquear a alguien a propósito cueste mucho.</li>
 *   <li><b>por IP (20):</b> frena a quien prueba muchos correos desde un lugar. Solo cuenta IP
 *       públicas (ver {@link #esIpDeCliente}).</li>
 * </ul>
 *
 * Un correo que no existe cuenta igual que uno real, para que el 429 no revele qué correos están
 * registrados.
 *
 * <p>Cada intento se reserva antes de comprobar la contraseña, en el mismo bloqueo que la
 * verificación: muchos intentos en paralelo no pueden pasar todos antes de que se cuente el primero.
 * Si el ingreso es correcto, la reserva se libera.
 *
 * <p>Vive en memoria, con un tope de claves por contador (se descartan las menos usadas): alcanza para
 * una sola instancia del backend. Con varias instancias, pasar a la base o a una caché compartida.
 */
@Component
public class LimitadorIntentos {

    public static final int MAXIMO_POR_CORREO_E_IP = 5;
    public static final int MAXIMO_POR_CORREO = 30;
    public static final int MAXIMO_POR_IP = 20;
    public static final Duration VENTANA = Duration.ofMinutes(15);
    static final int MAXIMO_DE_CLAVES = 10_000;

    /** Un intento ya contado. Si el ingreso sale bien, se devuelve a {@link #liberar}. */
    public record Reserva(String correo, String claveCorreoIp, String ipDeCliente, Instant momento) {
    }

    private final Clock reloj;
    private final Map<String, Deque<Instant>> porCorreoEIp = mapaConTope();
    private final Map<String, Deque<Instant>> porCorreo = mapaConTope();
    private final Map<String, Deque<Instant>> porIp = mapaConTope();

    public LimitadorIntentos(Clock reloj) {
        this.reloj = reloj;
    }

    /**
     * Cuenta un intento de ingreso. Lanza {@link DemasiadosIntentosException} (y no lo cuenta) si
     * alguno de los límites ya se alcanzó.
     */
    public synchronized Reserva reservar(String correo, String ip) {
        Instant ahora = reloj.instant();
        String claveCorreoIp = correo + "|" + ip;
        String ipDeCliente = esIpDeCliente(ip) ? ip : null;

        Duration espera = mayor(
                espera(porCorreoEIp, claveCorreoIp, MAXIMO_POR_CORREO_E_IP, ahora),
                espera(porCorreo, correo, MAXIMO_POR_CORREO, ahora),
                ipDeCliente == null ? Duration.ZERO : espera(porIp, ipDeCliente, MAXIMO_POR_IP, ahora));
        if (!espera.isZero()) {
            throw new DemasiadosIntentosException(espera);
        }

        sumar(porCorreoEIp, claveCorreoIp, ahora);
        sumar(porCorreo, correo, ahora);
        if (ipDeCliente != null) {
            sumar(porIp, ipDeCliente, ahora);
        }
        return new Reserva(correo, claveCorreoIp, ipDeCliente, ahora);
    }

    /**
     * El ingreso salió bien: el intento no cuenta como fallo y se reinicia el contador de ese correo
     * desde esa IP. Los contadores generales del correo y de la IP conservan los fallos anteriores.
     */
    public synchronized void liberar(Reserva reserva) {
        porCorreoEIp.remove(reserva.claveCorreoIp());
        quitar(porCorreo, reserva.correo(), reserva.momento());
        if (reserva.ipDeCliente() != null) {
            quitar(porIp, reserva.ipDeCliente(), reserva.momento());
        }
    }

    /** Borra todos los contadores. Lo usan las pruebas. */
    public synchronized void reiniciar() {
        porCorreoEIp.clear();
        porCorreo.clear();
        porIp.clear();
    }

    /**
     * Solo se limita por IP cuando es una IP pública, es decir, la de un cliente real. Si es de
     * loopback o de una red privada, en realidad es la de un proxy (la web de Next, una red de Docker o
     * un balanceador que no envió X-Forwarded-For) y la comparten todos los usuarios: contarla
     * dejaría a todo el personal sin poder ingresar por los fallos de una sola persona.
     */
    static boolean esIpDeCliente(String ip) {
        boolean ipv4 = ip != null && ip.matches("\\d{1,3}(\\.\\d{1,3}){3}");
        boolean ipv6 = ip != null && ip.contains(":") && ip.matches("[0-9a-zA-Z:.%]+");
        if (!ipv4 && !ipv6) {
            return false;
        }
        InetAddress direccion;
        try {
            // Con una IP literal (IPv4 con puntos o IPv6 con ':') no hay consulta DNS.
            direccion = InetAddress.getByName(ip);
        } catch (UnknownHostException e) {
            return false;
        }
        byte[] bytes = direccion.getAddress();
        boolean redCompartida = bytes.length == 4 && (bytes[0] & 0xFF) == 100 && (bytes[1] & 0xC0) == 64; // 100.64.0.0/10
        boolean localUnicaIpv6 = bytes.length == 16 && (bytes[0] & 0xFE) == 0xFC; // fc00::/7
        return !(direccion.isLoopbackAddress()
                || direccion.isSiteLocalAddress()
                || direccion.isLinkLocalAddress()
                || direccion.isAnyLocalAddress()
                || redCompartida
                || localUnicaIpv6);
    }

    /** Cuánto falta para poder intentar de nuevo; cero si no hay bloqueo. */
    private static Duration espera(Map<String, Deque<Instant>> mapa, String clave, int maximo, Instant ahora) {
        Deque<Instant> intentos = mapa.get(clave);
        if (intentos == null) {
            return Duration.ZERO;
        }
        descartarViejos(intentos, ahora);
        if (intentos.isEmpty()) {
            mapa.remove(clave);
            return Duration.ZERO;
        }
        if (intentos.size() < maximo) {
            return Duration.ZERO;
        }
        // Se libera cuando el intento más antiguo de los que cuentan sale de la ventana.
        return Duration.between(ahora, intentos.peekFirst().plus(VENTANA));
    }

    private static void sumar(Map<String, Deque<Instant>> mapa, String clave, Instant momento) {
        mapa.computeIfAbsent(clave, k -> new ArrayDeque<>()).addLast(momento);
    }

    private static void quitar(Map<String, Deque<Instant>> mapa, String clave, Instant momento) {
        Deque<Instant> intentos = mapa.get(clave);
        if (intentos != null) {
            intentos.removeFirstOccurrence(momento);
            if (intentos.isEmpty()) {
                mapa.remove(clave);
            }
        }
    }

    private static void descartarViejos(Deque<Instant> intentos, Instant ahora) {
        Instant limite = ahora.minus(VENTANA);
        while (!intentos.isEmpty() && !intentos.peekFirst().isAfter(limite)) {
            intentos.removeFirst();
        }
    }

    private static Duration mayor(Duration... esperas) {
        Duration mayor = Duration.ZERO;
        for (Duration espera : esperas) {
            if (espera.compareTo(mayor) > 0) {
                mayor = espera;
            }
        }
        return mayor;
    }

    /** Mapa que descarta la clave menos usada cuando pasa de {@value #MAXIMO_DE_CLAVES}: la memoria no crece sin límite. */
    private static Map<String, Deque<Instant>> mapaConTope() {
        return new LinkedHashMap<>(256, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Deque<Instant>> masAntigua) {
                return size() > MAXIMO_DE_CLAVES;
            }
        };
    }

    int clavesEnMemoria() {
        synchronized (this) {
            return porCorreoEIp.size() + porCorreo.size() + porIp.size();
        }
    }
}
