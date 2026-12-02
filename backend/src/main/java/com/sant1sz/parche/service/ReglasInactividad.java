package com.sant1sz.parche.service;

import com.sant1sz.parche.model.SesionMesa;
import java.time.Duration;
import java.time.Instant;

/**
 * Cuándo una sesión de mesa se considera abandonada. "Actividad" es el último ingreso de un comensal
 * o el último cambio en un carrito o pedido de la sesión ({@code sesion_mesa.ultima_actividad_en}).
 * Se evalúa al escanear la mesa: por ahora no hay tareas programadas.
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
