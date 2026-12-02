package com.sant1sz.parche.config;

import com.sant1sz.parche.service.MesaService;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Configuración de Spring MVC propia de Parche. */
@Configuration(proxyBeanMethods = false)
public class WebConfig implements WebMvcConfigurer {

    private final MesaService mesas;

    public WebConfig(MesaService mesas) {
        this.mesas = mesas;
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new ResolvedorComensal(mesas));
    }
}
