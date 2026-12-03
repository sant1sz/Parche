package com.sant1sz.parche.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Propiedades de las conexiones de tiempo real (service/TiempoRealService). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropiedadesTiempoReal.class)
public class TiempoRealConfig {
}
