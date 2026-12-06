package com.sant1sz.parche.service;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECFieldFp;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.EllipticCurve;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cifrado de los mensajes push (RFC 8291, "Message Encryption for Web Push"), con el formato
 * {@code aes128gcm} del RFC 8188. Solo usa el JDK: ECDH sobre P-256, HKDF con HmacSHA256 y AES-128-GCM.
 *
 * <p>El servicio de push (Google, Apple, Mozilla) transporta el mensaje pero no puede leerlo: solo el
 * dispositivo tiene la clave privada que corresponde a su {@code p256dh}. La prueba
 * {@code CifradoPushTest} reproduce el ejemplo del apéndice A del RFC valor por valor.
 */
public final class CifradoPush {

    /** Tamaño de registro del encabezado (RFC 8188). Un mensaje de Parche cabe en un solo registro. */
    static final int TAMANO_REGISTRO = 4096;
    /** Lo más largo que puede ser el texto: el registro menos la etiqueta de GCM (16) y el delimitador (1). */
    public static final int MAXIMO_TEXTO = TAMANO_REGISTRO - 16 - 1;

    private static final byte[] INFO_WEBPUSH = "WebPush: info\0".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] INFO_CEK = "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] INFO_NONCE = "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII);
    private static final SecureRandom AZAR = new SecureRandom();
    private static final ECParameterSpec P256 = parametrosP256();

    private CifradoPush() {
    }

    /** Las claves que salen del secreto compartido (RFC 8291, sección 3.4; los nombres del apéndice A). */
    record Derivadas(byte[] prkKey, byte[] ikm, byte[] prk, byte[] cek, byte[] nonce) {
    }

    /**
     * Cifra {@code texto} para el dispositivo dueño de {@code uaPublica} (su p256dh) y {@code auth}, con
     * un par de claves efímero y una sal nuevos en cada mensaje. Devuelve el cuerpo de la petición:
     * encabezado (sal, tamaño de registro y clave pública efímera) y texto cifrado.
     */
    public static byte[] cifrar(byte[] uaPublica, byte[] auth, byte[] texto) {
        try {
            KeyPairGenerator generador = KeyPairGenerator.getInstance("EC");
            generador.initialize(P256, AZAR);
            KeyPair efimero = generador.generateKeyPair();
            byte[] sal = new byte[16];
            AZAR.nextBytes(sal);
            return cifrar(uaPublica, auth, texto, (ECPrivateKey) efimero.getPrivate(),
                    crudo((ECPublicKey) efimero.getPublic()), sal);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar el mensaje push", e);
        }
    }

    /** Lo mismo con la clave efímera y la sal dadas (para reproducir el ejemplo del RFC). */
    static byte[] cifrar(byte[] uaPublica, byte[] auth, byte[] texto, ECPrivateKey asPrivada, byte[] asPublica, byte[] sal) {
        if (texto.length > MAXIMO_TEXTO) {
            throw new IllegalArgumentException("El mensaje push no cabe en un registro: " + texto.length + " bytes");
        }
        byte[] ecdh = ecdh(asPrivada, clavePublica(uaPublica));
        Derivadas claves = derivar(ecdh, auth, uaPublica, asPublica, sal);

        // Un solo registro: el texto y el delimitador del último registro (0x02), sin relleno.
        byte[] relleno = Arrays.copyOf(texto, texto.length + 1);
        relleno[texto.length] = 2;
        byte[] cifrado = aesGcm(claves.cek(), claves.nonce(), relleno);

        return ByteBuffer.allocate(encabezado(sal, asPublica).length + cifrado.length)
                .put(encabezado(sal, asPublica))
                .put(cifrado)
                .array();
    }

    /** sal (16) | tamaño de registro (4) | largo de la clave (1) | clave pública efímera (65). */
    static byte[] encabezado(byte[] sal, byte[] asPublica) {
        return ByteBuffer.allocate(16 + 4 + 1 + asPublica.length)
                .put(sal)
                .putInt(TAMANO_REGISTRO)
                .put((byte) asPublica.length)
                .put(asPublica)
                .array();
    }

    static Derivadas derivar(byte[] ecdh, byte[] auth, byte[] uaPublica, byte[] asPublica, byte[] sal) {
        // HKDF con el secreto de autenticación como sal: combina el ECDH con el auth del dispositivo.
        byte[] prkKey = hmac(auth, ecdh);
        byte[] keyInfo = concatenar(INFO_WEBPUSH, uaPublica, asPublica, new byte[] {1});
        byte[] ikm = hmac(prkKey, keyInfo);
        // HKDF del RFC 8188 con la sal del mensaje: la clave y el nonce de AES-GCM.
        byte[] prk = hmac(sal, ikm);
        byte[] cek = Arrays.copyOf(hmac(prk, concatenar(INFO_CEK, new byte[] {1})), 16);
        byte[] nonce = Arrays.copyOf(hmac(prk, concatenar(INFO_NONCE, new byte[] {1})), 12);
        return new Derivadas(prkKey, ikm, prk, cek, nonce);
    }

    // ---------------------------------------------------------------------------------------------
    // Claves P-256

    /**
     * La clave pública sin comprimir (0x04 | x | y, 65 bytes). Rechaza lo que no sea un punto de la
     * curva: el JDK no lo verifica al construir la clave, y un punto falso filtra bits de la privada.
     */
    public static ECPublicKey clavePublica(byte[] crudo) {
        if (crudo.length != 65 || crudo[0] != 4) {
            throw new IllegalArgumentException("La clave pública no es un punto P-256 sin comprimir");
        }
        BigInteger x = new BigInteger(1, Arrays.copyOfRange(crudo, 1, 33));
        BigInteger y = new BigInteger(1, Arrays.copyOfRange(crudo, 33, 65));
        EllipticCurve curva = P256.getCurve();
        BigInteger p = ((ECFieldFp) curva.getField()).getP();
        if (x.compareTo(p) >= 0 || y.compareTo(p) >= 0
                || !y.modPow(BigInteger.TWO, p).equals(x.pow(3).add(curva.getA().multiply(x)).add(curva.getB()).mod(p))) {
            throw new IllegalArgumentException("La clave pública no está en la curva P-256");
        }
        try {
            return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(x, y), P256));
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Clave pública inválida", e);
        }
    }

    /** La clave privada a partir de su escalar (32 bytes). */
    public static ECPrivateKey clavePrivada(byte[] d) {
        if (d.length != 32) {
            throw new IllegalArgumentException("La clave privada P-256 tiene 32 bytes");
        }
        try {
            return (ECPrivateKey) KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(new BigInteger(1, d), P256));
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Clave privada inválida", e);
        }
    }

    /** 0x04 | x | y, cada coordenada en 32 bytes. */
    public static byte[] crudo(ECPublicKey clave) {
        return concatenar(new byte[] {4}, a32Bytes(clave.getW().getAffineX()), a32Bytes(clave.getW().getAffineY()));
    }

    static byte[] ecdh(ECPrivateKey privada, ECPublicKey publica) {
        try {
            KeyAgreement acuerdo = KeyAgreement.getInstance("ECDH");
            acuerdo.init(privada);
            acuerdo.doPhase(publica, true);
            return acuerdo.generateSecret();
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("No se pudo calcular el secreto compartido", e);
        }
    }

    // ---------------------------------------------------------------------------------------------

    static byte[] hmac(byte[] clave, byte[] datos) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clave, "HmacSHA256"));
            return mac.doFinal(datos);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 no está disponible", e);
        }
    }

    static byte[] aesGcm(byte[] clave, byte[] nonce, byte[] texto) {
        try {
            Cipher cifrador = Cipher.getInstance("AES/GCM/NoPadding");
            cifrador.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(clave, "AES"), new GCMParameterSpec(128, nonce));
            return cifrador.doFinal(texto);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-GCM no está disponible", e);
        }
    }

    static byte[] concatenar(byte[]... partes) {
        ByteBuffer buffer = ByteBuffer.allocate(Arrays.stream(partes).mapToInt(p -> p.length).sum());
        for (byte[] parte : partes) {
            buffer.put(parte);
        }
        return buffer.array();
    }

    /** base64url sin relleno, como los navegadores dan p256dh y auth. */
    public static byte[] decodificar(String base64url) {
        return Base64.getUrlDecoder().decode(base64url);
    }

    public static String codificar(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static byte[] a32Bytes(BigInteger valor) {
        byte[] bytes = valor.toByteArray();
        if (bytes.length == 32) {
            return bytes;
        }
        byte[] resultado = new byte[32];
        int largo = Math.min(bytes.length, 32);
        System.arraycopy(bytes, bytes.length - largo, resultado, 32 - largo, largo);
        return resultado;
    }

    private static ECParameterSpec parametrosP256() {
        try {
            AlgorithmParameters parametros = AlgorithmParameters.getInstance("EC");
            parametros.init(new ECGenParameterSpec("secp256r1"));
            return parametros.getParameterSpec(ECParameterSpec.class);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("P-256 no está disponible", e);
        }
    }

    static ECParameterSpec p256() {
        return P256;
    }
}
