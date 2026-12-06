package com.sant1sz.parche.service;

import com.sant1sz.parche.config.PropiedadesPush;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Identificación del servidor ante los servicios de push (RFC 8292, VAPID): cada envío lleva un JWT
 * firmado con ES256 y la clave pública. Así el servicio sabe que los mensajes de una suscripción vienen
 * siempre del mismo servidor, el único que tiene la clave privada.
 *
 * <p>Al arrancar revisa las claves: si hay una y no la otra, si no forman un par o si falta el contacto,
 * la aplicación no arranca (mejor que descubrirlo cuando un llamado no llega).
 */
@Component
public class FirmaVapid {

    /** Vida del JWT. El RFC permite hasta 24 h; con 12 h no importa un reloj algo corrido. */
    static final Duration VIDA = Duration.ofHours(12);

    private final boolean habilitada;
    private final ECPrivateKey privada;
    private final String publica;
    private final String contacto;
    private final JsonMapper json;

    public FirmaVapid(PropiedadesPush propiedades, JsonMapper json) {
        this.json = json;
        this.habilitada = propiedades.habilitado();
        if (!habilitada) {
            this.privada = null;
            this.publica = null;
            this.contacto = null;
            return;
        }
        if (vacio(propiedades.clavePublica()) || vacio(propiedades.clavePrivada())) {
            throw new IllegalStateException(
                    "Push: faltan VAPID_CLAVE_PUBLICA o VAPID_CLAVE_PRIVADA. Van las dos o ninguna (node web/scripts/claves-vapid.mjs).");
        }
        String contactoDado = propiedades.contacto() == null ? "" : propiedades.contacto().strip();
        if (!contactoDado.startsWith("mailto:") && !contactoDado.startsWith("https://")) {
            throw new IllegalStateException("Push: VAPID_CONTACTO debe ser \"mailto:...\" o \"https://...\".");
        }
        ECPublicKey clavePublica;
        try {
            clavePublica = CifradoPush.clavePublica(CifradoPush.decodificar(propiedades.clavePublica().strip()));
            this.privada = CifradoPush.clavePrivada(CifradoPush.decodificar(propiedades.clavePrivada().strip()));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Push: las claves VAPID no son claves P-256 en base64url.", e);
        }
        if (!formanUnPar(privada, clavePublica)) {
            throw new IllegalStateException("Push: VAPID_CLAVE_PUBLICA y VAPID_CLAVE_PRIVADA no forman un par.");
        }
        this.publica = CifradoPush.codificar(CifradoPush.crudo(clavePublica));
        this.contacto = contactoDado;
    }

    public boolean habilitada() {
        return habilitada;
    }

    /** La clave pública en base64url: la web la pasa al navegador al suscribirse (applicationServerKey). */
    public String clavePublica() {
        return publica;
    }

    /**
     * El valor de {@code Authorization} para un envío: {@code vapid t=<JWT>, k=<clave pública>}. La
     * audiencia es el origen del servicio de push (esquema, host y puerto del endpoint).
     */
    public String autorizacion(String audiencia, Instant ahora) {
        if (!habilitada) {
            throw new IllegalStateException("Push sin configurar");
        }
        Map<String, Object> cabecera = new LinkedHashMap<>();
        cabecera.put("typ", "JWT");
        cabecera.put("alg", "ES256");
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("aud", audiencia);
        datos.put("exp", ahora.plus(VIDA).getEpochSecond());
        datos.put("sub", contacto);
        String firmado = parte(cabecera) + "." + parte(datos);
        return "vapid t=" + firmado + "." + CifradoPush.codificar(firmar(privada, firmado.getBytes(StandardCharsets.US_ASCII)))
                + ", k=" + publica;
    }

    private String parte(Map<String, Object> contenido) {
        return CifradoPush.codificar(json.writeValueAsBytes(contenido));
    }

    /** ES256: ECDSA con SHA-256 y la firma como r | s (64 bytes), el formato de JWS. */
    static byte[] firmar(ECPrivateKey clave, byte[] datos) {
        try {
            Signature firma = Signature.getInstance("SHA256withECDSAinP1363Format");
            firma.initSign(clave, new SecureRandom());
            firma.update(datos);
            return firma.sign();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo firmar el JWT de VAPID", e);
        }
    }

    static boolean verificar(ECPublicKey clave, byte[] datos, byte[] firmaDada) {
        try {
            Signature firma = Signature.getInstance("SHA256withECDSAinP1363Format");
            firma.initVerify(clave);
            firma.update(datos);
            return firma.verify(firmaDada);
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    private static boolean formanUnPar(ECPrivateKey privada, ECPublicKey publica) {
        byte[] prueba = "parche".getBytes(StandardCharsets.US_ASCII);
        return verificar(publica, prueba, firmar(privada, prueba));
    }

    private static boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
