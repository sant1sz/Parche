package com.sant1sz.parche.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sant1sz.parche.exception.DemasiadosIntentosException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Reglas del limitador de intentos que no necesitan la aplicación completa. */
@DisplayName("Limitador de intentos")
class LimitadorIntentosTest {

    @Test
    @DisplayName("50 intentos en paralelo con el mismo correo e IP: solo pasan 5")
    void enParalelo() throws Exception {
        LimitadorIntentos limitador = new LimitadorIntentos(Clock.systemUTC());
        int hilos = 50;
        CountDownLatch salida = new CountDownLatch(1);
        AtomicInteger aceptados = new AtomicInteger();
        AtomicInteger rechazados = new AtomicInteger();

        try (ExecutorService ejecutor = Executors.newFixedThreadPool(hilos)) {
            List<Future<?>> tareas = new ArrayList<>();
            for (int i = 0; i < hilos; i++) {
                tareas.add(ejecutor.submit(() -> {
                    salida.await();
                    try {
                        limitador.reservar("dueno@cafelaceiba.example", "203.0.113.1");
                        aceptados.incrementAndGet();
                    } catch (DemasiadosIntentosException e) {
                        rechazados.incrementAndGet();
                    }
                    return null;
                }));
            }
            salida.countDown();
            for (Future<?> tarea : tareas) {
                tarea.get(10, TimeUnit.SECONDS);
            }
        }
        assertThat(aceptados.get()).isEqualTo(LimitadorIntentos.MAXIMO_POR_CORREO_E_IP);
        assertThat(rechazados.get()).isEqualTo(hilos - LimitadorIntentos.MAXIMO_POR_CORREO_E_IP);
    }

    @Test
    @DisplayName("un intento liberado (ingreso correcto) no cuenta como fallo")
    void liberar() {
        LimitadorIntentos limitador = new LimitadorIntentos(Clock.systemUTC());
        for (int i = 0; i < 20; i++) {
            limitador.liberar(limitador.reservar("cocina@cafelaceiba.example", "203.0.113.2"));
        }
        assertThat(limitador.clavesEnMemoria()).isZero();
    }

    @Test
    @DisplayName("la memoria tiene tope: con muchos correos distintos se descartan los menos usados")
    void topeDeMemoria() {
        LimitadorIntentos limitador = new LimitadorIntentos(Clock.systemUTC());
        for (int i = 0; i < LimitadorIntentos.MAXIMO_DE_CLAVES + 500; i++) {
            limitador.reservar("correo-" + i + "@ataque.example", "10.0.0.1");
        }
        assertThat(limitador.clavesEnMemoria()).isLessThanOrEqualTo(3 * LimitadorIntentos.MAXIMO_DE_CLAVES);
    }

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
