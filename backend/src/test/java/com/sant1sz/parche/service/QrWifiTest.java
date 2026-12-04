package com.sant1sz.parche.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("El texto y los módulos del código QR del Wi-Fi")
class QrWifiTest {

    @Test
    @DisplayName("escapa la barra invertida, el punto y coma, la coma, los dos puntos y las comillas")
    void escapar() {
        assertThat(QrWifi.escapar("a\\b;c,d:e\"f g")).isEqualTo("a\\\\b\\;c\\,d\\:e\\\"f g");
        assertThat(QrWifi.escapar("Café Ñ")).isEqualTo("Café Ñ");
    }

    @Test
    @DisplayName("WPA con clave; sin clave, una red abierta")
    void contenido() {
        assertThat(QrWifi.contenido("Ceiba", "clave-de-8")).isEqualTo("WIFI:T:WPA;S:Ceiba;P:clave-de-8;;");
        assertThat(QrWifi.contenido("Ceiba", null)).isEqualTo("WIFI:T:nopass;S:Ceiba;;");
    }

    @Test
    @DisplayName("los módulos forman un cuadrado de 1 y 0, sin margen, aun con la red y la clave más largas")
    void modulos() {
        List<String> filas = QrWifi.modulos("ñ".repeat(16), "~".repeat(63));
        assertThat(filas).isNotEmpty().allSatisfy(fila -> assertThat(fila).hasSize(filas.size()).matches("[01]+"));
        // Sin margen: la esquina es el patrón de posición, oscuro.
        assertThat(filas.get(0)).startsWith("1111111");
    }
}
