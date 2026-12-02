package com.sant1sz.parche.config;

import com.sant1sz.parche.repository.UsuarioRepository;
import com.sant1sz.parche.service.ServicioTokens;
import java.time.Clock;
import java.time.Duration;
import javax.crypto.SecretKey;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.json.JsonMapper;

/**
 * Seguridad de la API.
 *
 * <ul>
 *   <li>El personal se autentica con un JWT (HS256) en la cookie httpOnly {@value PropiedadesSeguridad#NOMBRE_COOKIE}
 *       o en {@code Authorization: Bearer}. Sin sesión de servidor.</li>
 *   <li>CSRF: la cookie va con SameSite=Lax, así que el navegador no la envía en peticiones que
 *       cambian datos (POST, PUT, PATCH, DELETE) iniciadas desde otro sitio. Por eso ningún GET puede
 *       cambiar datos (lo verifica GetSoloLecturaTest) y no hace falta un token CSRF aparte.</li>
 *   <li>Las rutas públicas están en {@link RutasPublicas}; el resto exige sesión. Los permisos por
 *       rol se ponen con {@code @PreAuthorize} en cada endpoint.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@EnableConfigurationProperties(PropiedadesSeguridad.class)
public class SeguridadConfig {

    @Bean
    SecretKey claveJwt(PropiedadesSeguridad propiedades) {
        return propiedades.clave();
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey claveJwt) {
        return NimbusJwtEncoder.withSecretKey(claveJwt).algorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey claveJwt, Clock reloj) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(claveJwt).macAlgorithm(MacAlgorithm.HS256).build();
        JwtTimestampValidator vigencia = new JwtTimestampValidator(Duration.ZERO);
        vigencia.setClock(reloj);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                vigencia, new JwtIssuerValidator(PropiedadesSeguridad.EMISOR)));
        return decoder;
    }

    /** BCrypt, guardado como "{bcrypt}$2a$..." para poder cambiar de algoritmo sin romper los hashes viejos. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    SecurityFilterChain cadenaDeSeguridad(
            HttpSecurity http, UsuarioRepository usuarios, ServicioTokens tokens, JsonMapper json) throws Exception {
        RespuestasSeguridad respuestas = new RespuestasSeguridad(json);

        http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(rutas -> rutas
                        .requestMatchers(RutasPublicas.TODAS).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(servidor -> servidor
                        .bearerTokenResolver(new ResolvedorToken())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(new ConvertidorSesion(usuarios)))
                        .authenticationEntryPoint(respuestas)
                        .accessDeniedHandler(respuestas))
                .exceptionHandling(errores -> errores
                        .authenticationEntryPoint(respuestas)
                        .accessDeniedHandler(respuestas))
                .addFilterAfter(new FiltroRenovacion(tokens), BearerTokenAuthenticationFilter.class);
        return http.build();
    }
}
