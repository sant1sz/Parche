package com.sant1sz.parche.config;

import java.time.Duration;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuración de la sesión del personal.
 *
 * @param jwtSecreto  clave HS256 en Base64, de al menos 32 bytes (variable JWT_SECRETO)
 * @param jwtDuracion cuánto dura un token; se renueva solo cuando pasa la mitad (JWT_DURACION)
 * @param cookieSegura si la cookie lleva Secure (solo HTTPS). En local, sin HTTPS, va en false.
 */
@ConfigurationProperties("parche.seguridad")
public record PropiedadesSeguridad(
        String jwtSecreto,
        @DefaultValue("PT12H") Duration jwtDuracion,
        @DefaultValue("true") boolean cookieSegura) {

    public static final String NOMBRE_COOKIE = "parche_sesion";
    public static final String EMISOR = "parche";
    private static final int BYTES_MINIMOS = 32;

    /** Clave para firmar y validar los JWT. Falla con un mensaje claro si falta o es corta. */
    public SecretKey clave() {
        if (jwtSecreto == null || jwtSecreto.isBlank()) {
            throw new IllegalStateException(
                    "Falta JWT_SECRETO: una clave en Base64 de al menos 32 bytes. Ver .env.example.");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(jwtSecreto.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("JWT_SECRETO no está en Base64. Ver .env.example.", e);
        }
        if (bytes.length < BYTES_MINIMOS) {
            throw new IllegalStateException(
                    "JWT_SECRETO es muy corto: tiene " + bytes.length + " bytes y necesita al menos 32.");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}
