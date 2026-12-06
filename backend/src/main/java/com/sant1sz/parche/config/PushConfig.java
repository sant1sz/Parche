package com.sant1sz.parche.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Propiedades de las notificaciones push (service/PushService y service/FirmaVapid). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropiedadesPush.class)
public class PushConfig {
}
