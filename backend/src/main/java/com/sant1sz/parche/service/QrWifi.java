package com.sant1sz.parche.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * El código QR para conectarse a una red Wi-Fi sin escribir la clave: la cámara del celular lo reconoce
 * ("WIFI:T:WPA;S:red;P:clave;;"). Lo genera ZXing; la web lo dibuja con los tokens de docs/diseno
 * ("Códigos QR"), con su margen claro alrededor.
 */
public final class QrWifi {

    private QrWifi() {
    }

    /** El texto del código. Sin clave, una red abierta. */
    static String contenido(String red, String clave) {
        return clave == null
                ? "WIFI:T:nopass;S:" + escapar(red) + ";;"
                : "WIFI:T:WPA;S:" + escapar(red) + ";P:" + escapar(clave) + ";;";
    }

    /** En el formato de Wi-Fi, la barra invertida, el punto y coma, la coma, los dos puntos y las comillas van escapados. */
    static String escapar(String texto) {
        StringBuilder resultado = new StringBuilder(texto.length());
        for (char c : texto.toCharArray()) {
            if (c == '\\' || c == ';' || c == ',' || c == ':' || c == '"') {
                resultado.append('\\');
            }
            resultado.append(c);
        }
        return resultado.toString();
    }

    /**
     * Los módulos del código, fila por fila: "1" oscuro y "0" claro, sin el margen (lo pone quien lo
     * dibuja). Corrección de errores M: aguanta una tarjeta un poco gastada.
     */
    public static List<String> modulos(String red, String clave) {
        BitMatrix matriz;
        try {
            matriz = new QRCodeWriter().encode(contenido(red, clave), BarcodeFormat.QR_CODE, 0, 0, Map.of(
                    EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M,
                    EncodeHintType.CHARACTER_SET, "UTF-8",
                    EncodeHintType.MARGIN, 0));
        } catch (WriterException e) {
            // Una red de 32 bytes y una clave de 63 caben de sobra: no debería pasar.
            throw new IllegalStateException("No se pudo generar el código del Wi-Fi.", e);
        }
        List<String> filas = new ArrayList<>(matriz.getHeight());
        for (int y = 0; y < matriz.getHeight(); y++) {
            StringBuilder fila = new StringBuilder(matriz.getWidth());
            for (int x = 0; x < matriz.getWidth(); x++) {
                fila.append(matriz.get(x, y) ? '1' : '0');
            }
            filas.add(fila.toString());
        }
        return filas;
    }
}
