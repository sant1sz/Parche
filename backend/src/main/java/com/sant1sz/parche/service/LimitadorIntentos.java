package com.sant1sz.parche.service;

import com.sant1sz.parche.exception.DemasiadosIntentosException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Freno a la fuerza bruta en el ingreso del personal. Cuenta los intentos fallidos en una ventana
 * de 15 minutos por correo (5) y por IP (20). El límite por correo cuenta igual si el correo no
 * existe, para que el 429 no revele qué correos están registrados.
 *
 * <p>Vive en memoria: alcanza para una sola instancia del backend. Con varias instancias, pasar a la base.
 */
@Component
public class LimitadorIntentos {

    public static final int MAXIMO_POR_CORREO = 5;
    public static final int MAXIMO_POR_IP = 20;
    public static final Duration VENTANA = Duration.ofMinutes(15);
    private static final int LIMPIAR_DESDE = 10_000;

    private final Clock reloj;
    private final Map<String, Deque<Instant>> porCorreo = new HashMap<>();
    private final Map<String, Deque<Instant>> porIp = new HashMap<>();

    public LimitadorIntentos(Clock reloj) {
        this.reloj = reloj;
    }

    /** Lanza {@link DemasiadosIntentosException} si el correo o la IP ya llegaron a su límite. */
    public synchronized void verificar(String correo, String ip) {
        Instant ahora = reloj.instant();
        Duration esperaCorreo = espera(porCorreo, correo, MAXIMO_POR_CORREO, ahora);
        Duration esperaIp = esIpDeCliente(ip) ? espera(porIp, ip, MAXIMO_POR_IP, ahora) : Duration.ZERO;
        Duration espera = esperaCorreo.compareTo(esperaIp) >= 0 ? esperaCorreo : esperaIp;
        if (!espera.isZero()) {
            throw new DemasiadosIntentosException(espera);
        }
    }

    public synchronized void registrarFallo(String correo, String ip) {
        Instant ahora = reloj.instant();
        porCorreo.computeIfAbsent(correo, k -> new ArrayDeque<>()).addLast(ahora);
        if (esIpDeCliente(ip)) {
            porIp.computeIfAbsent(ip, k -> new ArrayDeque<>()).addLast(ahora);
        }
        if (porCorreo.size() + porIp.size() > LIMPIAR_DESDE) {
            limpiar(porCorreo, ahora);
            limpiar(porIp, ahora);
        }
    }

    /** Un ingreso correcto reinicia el contador del correo, pero no el de la IP. */
    public synchronized void registrarExito(String correo) {
        porCorreo.remove(correo);
    }

    /** Borra todos los contadores. Lo usan las pruebas. */
    public synchronized void reiniciar() {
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
        boolean ipv6 = ip != null && ip.contains(":") && ip.matches("[0-9a-fA-F:.%a-zA-Z0-9]+");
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
        Deque<Instant> fallos = mapa.get(clave);
        if (fallos == null) {
            return Duration.ZERO;
        }
        descartarViejos(fallos, ahora);
        if (fallos.isEmpty()) {
            mapa.remove(clave);
            return Duration.ZERO;
        }
        if (fallos.size() < maximo) {
            return Duration.ZERO;
        }
        // Se libera cuando el fallo más antiguo de los que cuentan sale de la ventana.
        Instant libre = fallos.peekFirst().plus(VENTANA);
        return Duration.between(ahora, libre);
    }

    private static void descartarViejos(Deque<Instant> fallos, Instant ahora) {
        Instant limite = ahora.minus(VENTANA);
        while (!fallos.isEmpty() && !fallos.peekFirst().isAfter(limite)) {
            fallos.removeFirst();
        }
    }

    private static void limpiar(Map<String, Deque<Instant>> mapa, Instant ahora) {
        mapa.values().forEach(fallos -> descartarViejos(fallos, ahora));
        mapa.values().removeIf(Deque::isEmpty);
    }
}
