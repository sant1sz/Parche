package com.sant1sz.parche.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sant1sz.parche.config.PropiedadesPush;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** El JWT de VAPID (RFC 8292) y la revisión de las claves al arrancar. */
@DisplayName("VAPID (RFC 8292)")
class FirmaVapidTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** Un par de claves VAPID como las da web/scripts/claves-vapid.mjs (base64url). */
    record Claves(String publica, String privada, ECPublicKey clavePublica) {

        static Claves nuevas() {
            try {
                KeyPairGenerator generador = KeyPairGenerator.getInstance("EC");
                generador.initialize(CifradoPush.p256());
                KeyPair par = generador.generateKeyPair();
                ECPublicKey publica = (ECPublicKey) par.getPublic();
                byte[] d = ((ECPrivateKey) par.getPrivate()).getS().toByteArray();
                byte[] d32 = new byte[32];
                int largo = Math.min(d.length, 32);
                System.arraycopy(d, d.length - largo, d32, 32 - largo, largo);
                return new Claves(CifradoPush.codificar(CifradoPush.crudo(publica)), CifradoPush.codificar(d32), publica);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }

    static PropiedadesPush propiedades(String publica, String privada, String contacto) {
        return new PropiedadesPush(publica, privada, contacto, List.of("fcm.googleapis.com"), true, 2, 10,
                Duration.ofSeconds(5), Duration.ofDays(30), 10);
    }

    @Test
    @DisplayName("el JWT es ES256, con aud, exp y sub, y su firma se verifica con la clave pública")
    void jwtFirmado() throws Exception {
        Claves claves = Claves.nuevas();
        FirmaVapid vapid = new FirmaVapid(propiedades(claves.publica(), claves.privada(), "mailto:dueno@ejemplo.example"), JSON);
        Instant ahora = Instant.parse("2026-12-05T15:00:00Z");

        String autorizacion = vapid.autorizacion("https://fcm.googleapis.com", ahora);

        assertThat(autorizacion).startsWith("vapid t=").endsWith(", k=" + claves.publica());
        String jwt = autorizacion.substring("vapid t=".length(), autorizacion.indexOf(", k="));
        String[] partes = jwt.split("\\.");
        assertThat(partes).hasSize(3);
        @SuppressWarnings("unchecked")
        Map<String, Object> cabecera = JSON.readValue(CifradoPush.decodificar(partes[0]), Map.class);
        @SuppressWarnings("unchecked")
        Map<String, Object> datos = JSON.readValue(CifradoPush.decodificar(partes[1]), Map.class);
        assertThat(cabecera).containsEntry("typ", "JWT").containsEntry("alg", "ES256");
        assertThat(datos).containsEntry("aud", "https://fcm.googleapis.com").containsEntry("sub", "mailto:dueno@ejemplo.example");
        long exp = ((Number) datos.get("exp")).longValue();
        assertThat(exp).as("vence en 12 h, nunca más de 24 h").isEqualTo(ahora.plus(Duration.ofHours(12)).getEpochSecond());

        byte[] firma = CifradoPush.decodificar(partes[2]);
        assertThat(firma).as("ES256 en JWS: r | s, 64 bytes").hasSize(64);
        byte[] firmado = (partes[0] + "." + partes[1]).getBytes(StandardCharsets.US_ASCII);
        assertThat(FirmaVapid.verificar(claves.clavePublica(), firmado, firma)).isTrue();
        firmado[firmado.length - 1] ^= 1;
        assertThat(FirmaVapid.verificar(claves.clavePublica(), firmado, firma)).as("otro contenido no verifica").isFalse();
        assertThat(FirmaVapid.verificar(Claves.nuevas().clavePublica(), (partes[0] + "." + partes[1]).getBytes(StandardCharsets.US_ASCII), firma))
                .as("otra clave no verifica").isFalse();
    }

    @Test
    @DisplayName("sin claves, el push queda apagado")
    void sinClaves() {
        FirmaVapid vapid = new FirmaVapid(propiedades("", "", ""), JSON);
        assertThat(vapid.habilitada()).isFalse();
        assertThat(vapid.clavePublica()).isNull();
        assertThatThrownBy(() -> vapid.autorizacion("https://fcm.googleapis.com", Instant.now())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("una clave sin la otra, claves que no forman un par o sin contacto: no arranca")
    void clavesMalConfiguradas() {
        Claves claves = Claves.nuevas();
        Claves otras = Claves.nuevas();
        assertThatThrownBy(() -> new FirmaVapid(propiedades(claves.publica(), "", "mailto:a@b.example"), JSON))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Van las dos o ninguna");
        assertThatThrownBy(() -> new FirmaVapid(propiedades("", claves.privada(), "mailto:a@b.example"), JSON))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new FirmaVapid(propiedades(claves.publica(), otras.privada(), "mailto:a@b.example"), JSON))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("no forman un par");
        assertThatThrownBy(() -> new FirmaVapid(propiedades(claves.publica(), claves.privada(), ""), JSON))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("VAPID_CONTACTO");
        assertThatThrownBy(() -> new FirmaVapid(propiedades("no-es-una-clave", claves.privada(), "mailto:a@b.example"), JSON))
                .isInstanceOf(IllegalStateException.class);
    }
}
