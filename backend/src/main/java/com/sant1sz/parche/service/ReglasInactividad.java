package com.sant1sz.parche.service;

import com.sant1sz.parche.model.SesionMesa;
import java.time.Duration;
import java.time.Instant;

/**
 * Los tiempos sin actividad después de los cuales una sesión de mesa puede darse por abandonada.
 * "Actividad" es lo que cambia algo en la mesa ({@code sesion_mesa.ultima_actividad_en}): pedir,
 * cambiar el carrito, pagar o llamar alguien confirmado, o que el mesero confirme o quite a alguien. Pasado el tiempo,
 * la sesión solo queda abandonada si no tiene nada pendiente: eso lo decide {@link InactividadService}.
 * No hay tareas programadas: se evalúa cuando alguien toca la mesa.
 */
public final class ReglasInactividad {

    /** Sin ningún comensal confirmado: probablemente nadie llegó a pedir, o fue una foto del QR. */
    public static final Duration SIN_CONFIRMAR = Duration.ofMinutes(30);
    /** Con algún comensal confirmado: el grupo ya se fue y nadie cerró la mesa. */
    public static final Duration CONFIRMADA = Duration.ofHours(3);
    /** En la vista del mesero se marcan las mesas sin actividad desde hace más que esto. */
    public static final Duration AVISO_AL_MESERO = Duration.ofHours(2);

    private ReglasInactividad() {
    }

    public static boolean abandonada(SesionMesa sesion, boolean tieneConfirmados, Instant ahora) {
        Duration limite = tieneConfirmados ? CONFIRMADA : SIN_CONFIRMAR;
        return sinActividad(sesion, ahora).compareTo(limite) >= 0;
    }

    public static boolean revisar(SesionMesa sesion, Instant ahora) {
        return sinActividad(sesion, ahora).compareTo(AVISO_AL_MESERO) > 0;
    }

    public static Duration sinActividad(SesionMesa sesion, Instant ahora) {
        Duration tiempo = Duration.between(sesion.getUltimaActividadEn(), ahora);
        return tiempo.isNegative() ? Duration.ZERO : tiempo;
    }
}
