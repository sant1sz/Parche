package com.sant1sz.parche.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Qué IPs cuentan para el límite por IP: solo las públicas, que son las de un cliente real. */
@DisplayName("IP de cliente para el límite de intentos")
class LimitadorIntentosTest {

    @Test
    @DisplayName("las IP públicas cuentan")
    void publicas() {
        assertThat(LimitadorIntentos.esIpDeCliente("203.0.113.9")).isTrue();
        assertThat(LimitadorIntentos.esIpDeCliente("181.49.10.20")).isTrue();
        assertThat(LimitadorIntentos.esIpDeCliente("2001:db8::1")).isTrue();
    }

    @Test
    @DisplayName("loopback, redes privadas, compartidas y de enlace local no cuentan")
    void deProxy() {
        for (String ip : new String[] {"127.0.0.1", "::1", "0:0:0:0:0:0:0:1", "10.0.0.5", "172.18.0.3",
                "192.168.1.10", "100.64.0.1", "169.254.1.1", "fe80::1", "fd12:3456::1", "0.0.0.0"}) {
            assertThat(LimitadorIntentos.esIpDeCliente(ip)).as(ip).isFalse();
        }
    }

    @Test
    @DisplayName("lo que no es una IP literal no cuenta (y no provoca consultas DNS)")
    void noEsIp() {
        for (String valor : new String[] {null, "", "cafe", "localhost", "ejemplo.com", "1.2.3"}) {
            assertThat(LimitadorIntentos.esIpDeCliente(valor)).as(String.valueOf(valor)).isFalse();
        }
    }
}
