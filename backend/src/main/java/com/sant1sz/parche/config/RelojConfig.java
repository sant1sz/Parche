package com.sant1sz.parche.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Reloj de la aplicación. Inyectarlo (en vez de usar Instant.now()) permite probar vencimientos. */
@Configuration(proxyBeanMethods = false)
public class RelojConfig {

    @Bean
    Clock reloj() {
        return Clock.systemUTC();
    }
}
