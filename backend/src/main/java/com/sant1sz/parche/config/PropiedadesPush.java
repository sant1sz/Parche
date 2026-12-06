package com.sant1sz.parche.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Notificaciones push (Web Push con VAPID). Sin las dos claves, el push queda apagado: la web no ofrece
 * activarlo y nada se envía. Las claves se generan con {@code node web/scripts/claves-vapid.mjs} y solo
 * llegan por variables de entorno.
 *
 * @param clavePublica        VAPID_CLAVE_PUBLICA: P-256 sin comprimir (65 bytes), en base64url
 * @param clavePrivada        VAPID_CLAVE_PRIVADA: el escalar de la clave privada (32 bytes), en base64url
 * @param contacto            VAPID_CONTACTO: "mailto:..." o "https://...", para que el servicio de push
 *                            sepa a quién escribir si algo anda mal
 * @param serviciosPermitidos hosts de los servicios de push a los que se envía; "*." al inicio acepta
 *                            subdominios. Ningún otro endpoint se acepta (el servidor no hace peticiones
 *                            a direcciones que elija otro).
 * @param soloHttps           exigir https y el puerto 443 en los endpoints. Solo las pruebas lo apagan.
 * @param hilos               hilos que envían; una petición lenta no frena la acción que la causó
 * @param cola                envíos esperando; si se llena, los nuevos se descartan (con un registro)
 * @param espera              cuánto se espera a un servicio de push, para conectar y para responder
 * @param vigencia            una suscripción que el dispositivo no confirma en este tiempo se borra
 * @param maximoPorUsuario    dispositivos por persona; uno más reemplaza al que lleva más tiempo sin verse
 */
@ConfigurationProperties("parche.push")
public record PropiedadesPush(
        String clavePublica,
        String clavePrivada,
        String contacto,
        @DefaultValue({"fcm.googleapis.com", "*.push.apple.com", "updates.push.services.mozilla.com", "*.notify.windows.com"})
        List<String> serviciosPermitidos,
        @DefaultValue("true") boolean soloHttps,
        @DefaultValue("2") int hilos,
        @DefaultValue("200") int cola,
        @DefaultValue("PT5S") Duration espera,
        @DefaultValue("P30D") Duration vigencia,
        @DefaultValue("10") int maximoPorUsuario) {

    /** El push está configurado: las dos claves. Una sin la otra no arranca (FirmaVapid). */
    public boolean habilitado() {
        return !vacio(clavePublica) || !vacio(clavePrivada);
    }

    static boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
