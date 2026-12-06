package com.sant1sz.parche.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Cifrado de Web Push contra el ejemplo del RFC 8291 (sección 5 y apéndice A): mismas claves, misma sal,
 * y cada valor intermedio y el cuerpo final iguales byte por byte. Los valores se copiaron del texto del
 * RFC (https://www.rfc-editor.org/rfc/rfc8291.txt), sin los espacios de presentación.
 */
@DisplayName("Cifrado de Web Push (RFC 8291)")
class CifradoPushTest {

    // Entradas (apéndice A).
    private static final String TEXTO = "V2hlbiBJIGdyb3cgdXAsIEkgd2FudCB0byBiZSBhIHdhdGVybWVsb24";
    private static final String AS_PUBLICA =
            "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8";
    private static final String AS_PRIVADA = "yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw";
    private static final String UA_PUBLICA =
            "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
    private static final String UA_PRIVADA = "q1dXpw3UpT5VOmu_cf_v6ih07Aems3njxI-JWgLcM94";
    private static final String SAL = "DGv6ra1nlYgDCS1FRnbzlw";
    private static final String AUTH = "BTBZMqHH6r4Tts7J_aSIgg";

    // Valores intermedios (apéndice A).
    private static final String ECDH = "kyrL1jIIOHEzg3sM2ZWRHDRB62YACZhhSlknJ672kSs";
    private static final String PRK_KEY = "Snr3JMxaHVDXHWJn5wdC52WjpCtd2EIEGBykDcZW32k";
    private static final String KEY_INFO = "V2ViUHVzaDogaW5mbwAEJXGyvs3942BVGq8e0PTNNmwRzr5VX4m8t7GGpTM5FzFo7OLr4BhZe9MEebhuPI-OztV3"
            + "ylkYfpJGmQ22ggCLDgT-M_SrDepxkU21WCP3O1SUj0EwbZIHMtu5pZpTKGSCIA5Zent7wmC6HCJ5mFgJkuk5cwAvMBKiiujwa7t45ewP";
    private static final String IKM = "S4lYMb_L0FxCeq0WhDx813KgSYqU26kOyzWUdsXYyrg";
    private static final String PRK = "09_eUZGrsvxChDCGRCdkLiDXrReGOEVeSCdCcPBSJSc";
    private static final String CEK = "oIhVW04MRdy2XN9CiKLxTg";
    private static final String NONCE = "4h_95klXJ5E_qnoN";
    private static final String ENCABEZADO =
            "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8";
    private static final String CIFRADO = "8pfeW0KbunFT06SuDKoJH9Ql87S1QUrdirN6GcG7sFz1y1sqLgVi1VhjVkHsUoEsbI_0LpXMuGvnzQ";

    // El cuerpo de la petición (sección 5).
    private static final String CUERPO = "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27ml"
            + "mlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPT"
            + "pK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN";

    private static byte[] b(String base64url) {
        return CifradoPush.decodificar(base64url);
    }

    @Test
    @DisplayName("el texto del ejemplo es \"When I grow up, I want to be a watermelon\"")
    void texto() {
        assertThat(new String(b(TEXTO), StandardCharsets.US_ASCII)).isEqualTo("When I grow up, I want to be a watermelon");
    }

    @Test
    @DisplayName("el secreto ECDH es el mismo desde el servidor y desde el dispositivo")
    void secretoCompartido() {
        ECPrivateKey asPrivada = CifradoPush.clavePrivada(b(AS_PRIVADA));
        ECPrivateKey uaPrivada = CifradoPush.clavePrivada(b(UA_PRIVADA));
        assertThat(CifradoPush.ecdh(asPrivada, CifradoPush.clavePublica(b(UA_PUBLICA)))).isEqualTo(b(ECDH));
        assertThat(CifradoPush.ecdh(uaPrivada, CifradoPush.clavePublica(b(AS_PUBLICA)))).isEqualTo(b(ECDH));
    }

    @Test
    @DisplayName("cada valor intermedio del apéndice A")
    void valoresIntermedios() {
        CifradoPush.Derivadas d = CifradoPush.derivar(b(ECDH), b(AUTH), b(UA_PUBLICA), b(AS_PUBLICA), b(SAL));
        assertThat(d.prkKey()).as("PRK_key").isEqualTo(b(PRK_KEY));
        assertThat(d.ikm()).as("IKM").isEqualTo(b(IKM));
        assertThat(d.prk()).as("PRK").isEqualTo(b(PRK));
        assertThat(d.cek()).as("CEK").isEqualTo(b(CEK));
        assertThat(d.nonce()).as("NONCE").isEqualTo(b(NONCE));
        // key_info: "WebPush: info" 0x00 ua_public as_public (sin el 0x01 de HKDF-Expand).
        assertThat(CifradoPush.concatenar("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), b(UA_PUBLICA), b(AS_PUBLICA)))
                .as("key_info").isEqualTo(b(KEY_INFO));
        assertThat(CifradoPush.encabezado(b(SAL), b(AS_PUBLICA))).as("encabezado de 86 bytes").hasSize(86).isEqualTo(b(ENCABEZADO));
    }

    @Test
    @DisplayName("el cuerpo cifrado es el de la sección 5, byte por byte")
    void cuerpoCompleto() {
        byte[] cuerpo = CifradoPush.cifrar(
                b(UA_PUBLICA), b(AUTH), b(TEXTO), CifradoPush.clavePrivada(b(AS_PRIVADA)), b(AS_PUBLICA), b(SAL));
        assertThat(Arrays.copyOfRange(cuerpo, 86, cuerpo.length)).as("texto cifrado").isEqualTo(b(CIFRADO));
        assertThat(cuerpo).hasSize(144).isEqualTo(b(CUERPO));
    }

    @Test
    @DisplayName("con claves y sal nuevas en cada mensaje, el dispositivo lo descifra")
    void idaYVuelta() throws Exception {
        KeyPairGenerator generador = KeyPairGenerator.getInstance("EC");
        generador.initialize(CifradoPush.p256());
        KeyPair dispositivo = generador.generateKeyPair();
        byte[] uaPublica = CifradoPush.crudo((ECPublicKey) dispositivo.getPublic());
        byte[] auth = new byte[16];
        new SecureRandom().nextBytes(auth);
        byte[] texto = "{\"titulo\":\"Mesa 4\",\"cuerpo\":\"Llamado al mesero\"}".getBytes(StandardCharsets.UTF_8);

        byte[] uno = CifradoPush.cifrar(uaPublica, auth, texto);
        byte[] otro = CifradoPush.cifrar(uaPublica, auth, texto);

        assertThat(uno).as("sal y clave efímera nuevas").isNotEqualTo(otro);
        assertThat(DescifradoPush.descifrar(uno, (ECPrivateKey) dispositivo.getPrivate(), uaPublica, auth)).isEqualTo(texto);
        assertThat(DescifradoPush.descifrar(otro, (ECPrivateKey) dispositivo.getPrivate(), uaPublica, auth)).isEqualTo(texto);
    }

    @Test
    @DisplayName("la ayuda de las pruebas descifra el ejemplo del RFC")
    void descifradoDelEjemplo() {
        assertThat(DescifradoPush.descifrar(b(CUERPO), CifradoPush.clavePrivada(b(UA_PRIVADA)), b(UA_PUBLICA), b(AUTH)))
                .isEqualTo(b(TEXTO));
    }

    @Test
    @DisplayName("una clave que no es un punto de P-256 se rechaza")
    void clavesInvalidas() {
        byte[] fueraDeLaCurva = b(UA_PUBLICA);
        fueraDeLaCurva[64] ^= 1;
        assertThatThrownBy(() -> CifradoPush.clavePublica(fueraDeLaCurva)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CifradoPush.clavePublica(Arrays.copyOf(b(UA_PUBLICA), 33))).isInstanceOf(IllegalArgumentException.class);
        byte[] comprimida = b(UA_PUBLICA);
        comprimida[0] = 2;
        assertThatThrownBy(() -> CifradoPush.clavePublica(comprimida)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CifradoPush.clavePrivada(new byte[31])).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("un mensaje que no cabe en un registro se rechaza")
    void mensajeLargo() {
        assertThatThrownBy(() -> CifradoPush.cifrar(b(UA_PUBLICA), b(AUTH), new byte[CifradoPush.MAXIMO_TEXTO + 1]))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
