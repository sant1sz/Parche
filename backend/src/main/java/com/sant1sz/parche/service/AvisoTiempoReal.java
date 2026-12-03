package com.sant1sz.parche.service;

/**
 * Algo cambió en una mesa. Los servicios lo publican dentro de su transacción y {@link TiempoRealService}
 * lo reparte después del commit: nunca se avisa de un cambio que se deshizo.
 *
 * <p>Los avisos no llevan datos de la mesa (ni nombres ni montos): quien los recibe vuelve a pedir lo
 * suyo con los GET de siempre, que aplican la visibilidad de cada uno.
 */
public sealed interface AvisoTiempoReal {

    Long idNegocio();

    Long idSesion();

    /** Entró alguien, lo confirmaron o lo quitaron, cambió un carrito o se envió un pedido. */
    record CambioEnMesa(Long idNegocio, Long idSesion) implements AvisoTiempoReal {
    }

    /**
     * Cambió lo que ve la cocina: un pedido se volvió visible (lo envió un comensal confirmado, o el
     * mesero confirmó a quien lo tenía retenido), cambió de estado o se canceló.
     */
    record CambioEnCocina(Long idNegocio, Long idSesion) implements AvisoTiempoReal {
    }

    /** El lugar de un comensal terminó (lo quitaron): se cierran sus conexiones. */
    record LugarTerminado(Long idNegocio, Long idSesion, Long idComensal) implements AvisoTiempoReal {
    }

    /** La sesión de la mesa terminó (la cerró el mesero o quedó abandonada): se cierran las conexiones de todos. */
    record MesaTerminada(Long idNegocio, Long idSesion) implements AvisoTiempoReal {
    }
}
