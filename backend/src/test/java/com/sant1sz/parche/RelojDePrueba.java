package com.sant1sz.parche;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Reloj que las pruebas pueden adelantar (vencimiento de la sesión, renovación, ventana del
 * limitador de intentos). Sin adelantar, marca la hora real.
 */
public class RelojDePrueba extends Clock {

    private volatile Duration adelanto = Duration.ZERO;

    public void avanzar(Duration tiempo) {
        adelanto = adelanto.plus(tiempo);
    }

    public void reiniciar() {
        adelanto = Duration.ZERO;
    }

    @Override
    public Instant instant() {
        return Instant.now().plus(adelanto);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zona) {
        return this;
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class Configuracion {

        @Bean
        @Primary
        RelojDePrueba relojDePrueba() {
            return new RelojDePrueba();
        }
    }
}
