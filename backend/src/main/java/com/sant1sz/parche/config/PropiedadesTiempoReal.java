package com.sant1sz.parche.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Conexiones de tiempo real (Server-Sent Events).
 *
 * @param latido            cada cuánto se envía un comentario vacío y se revalidan las conexiones.
 *                          Menos de 30 s: el proxy del rewrite de Next corta a los 30 s sin tráfico.
 * @param duracionMaxima    cuánto vive una conexión antes de pedirle a la web que reconecte
 * @param maximoPorComensal conexiones abiertas a la vez por comensal (pestañas); una más reemplaza a la más vieja
 * @param maximoPorUsuario  conexiones abiertas a la vez por persona del personal; una más reemplaza a la más vieja
 * @param maximoTotal       conexiones abiertas a la vez en todo el servidor; una más responde 429
 */
@ConfigurationProperties("parche.tiempo-real")
public record PropiedadesTiempoReal(
        @DefaultValue("PT20S") Duration latido,
        @DefaultValue("PT30M") Duration duracionMaxima,
        @DefaultValue("5") int maximoPorComensal,
        @DefaultValue("10") int maximoPorUsuario,
        @DefaultValue("2000") int maximoTotal) {
}
