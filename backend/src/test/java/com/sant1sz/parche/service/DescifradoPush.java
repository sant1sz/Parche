package com.sant1sz.parche.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.interfaces.ECPrivateKey;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Lo que hace el navegador al recibir un push (RFC 8291 del lado del dispositivo), para las pruebas:
 * lee el encabezado, deriva las mismas claves con la privada del dispositivo y descifra. Comprueba el
 * delimitador de último registro (0x02) y que no sobre nada.
 */
public final class DescifradoPush {

    private DescifradoPush() {
    }

    public static byte[] descifrar(byte[] cuerpo, ECPrivateKey uaPrivada, byte[] uaPublica, byte[] auth) {
        ByteBuffer buffer = ByteBuffer.wrap(cuerpo);
        byte[] sal = new byte[16];
        buffer.get(sal);
        int tamanoRegistro = buffer.getInt();
        int largoClave = buffer.get() & 0xff;
        byte[] asPublica = new byte[largoClave];
        buffer.get(asPublica);
        byte[] cifrado = new byte[buffer.remaining()];
        buffer.get(cifrado);
        if (tamanoRegistro != CifradoPush.TAMANO_REGISTRO || cifrado.length > tamanoRegistro) {
            throw new IllegalArgumentException("Encabezado inesperado");
        }

        byte[] ecdh = CifradoPush.ecdh(uaPrivada, CifradoPush.clavePublica(asPublica));
        CifradoPush.Derivadas claves = CifradoPush.derivar(ecdh, auth, uaPublica, asPublica, sal);
        byte[] relleno;
        try {
            Cipher descifrador = Cipher.getInstance("AES/GCM/NoPadding");
            descifrador.init(Cipher.DECRYPT_MODE, new SecretKeySpec(claves.cek(), "AES"), new GCMParameterSpec(128, claves.nonce()));
            relleno = descifrador.doFinal(cifrado);
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("No se pudo descifrar", e);
        }
        int fin = relleno.length - 1;
        while (fin >= 0 && relleno[fin] == 0) {
            fin--;
        }
        if (fin < 0 || relleno[fin] != 2) {
            throw new IllegalArgumentException("Falta el delimitador del último registro");
        }
        return Arrays.copyOf(relleno, fin);
    }

    public static String descifrarTexto(byte[] cuerpo, ECPrivateKey uaPrivada, byte[] uaPublica, byte[] auth) {
        return new String(descifrar(cuerpo, uaPrivada, uaPublica, auth), StandardCharsets.UTF_8);
    }
}
