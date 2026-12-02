package com.sant1sz.parche.service;

import com.sant1sz.parche.config.PropiedadesSeguridad;
import com.sant1sz.parche.config.UsuarioAutenticado;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Emite los JWT del personal y la cookie que los lleva. El token solo identifica al usuario
 * (sub), su negocio (neg) y su rol (rol); en cada petición se vuelve a leer el usuario de la base.
 */
@Service
public class ServicioTokens {

    private final JwtEncoder encoder;
    private final PropiedadesSeguridad propiedades;
    private final Clock reloj;

    public ServicioTokens(JwtEncoder encoder, PropiedadesSeguridad propiedades, Clock reloj) {
        this.encoder = encoder;
        this.propiedades = propiedades;
        this.reloj = reloj;
    }

    public Jwt emitir(UsuarioAutenticado usuario) {
        Instant ahora = reloj.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(PropiedadesSeguridad.EMISOR)
                .subject(String.valueOf(usuario.id()))
                .issuedAt(ahora)
                .expiresAt(ahora.plus(propiedades.jwtDuracion()))
                .claim("neg", usuario.idNegocio())
                .claim("rol", usuario.rol().name())
                .build();
        JwsHeader cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(cabecera, claims));
    }

    /**
     * Cookie de sesión: httpOnly (el JavaScript de la página no la lee), SameSite=Lax (no viaja en
     * peticiones que cambian datos desde otro sitio) y Secure fuera de desarrollo local.
     */
    public ResponseCookie cookie(Jwt token) {
        return base(token.getTokenValue()).maxAge(propiedades.jwtDuracion()).build();
    }

    /** Cookie que borra la sesión en el navegador. */
    public ResponseCookie cookieVencida() {
        return base("").maxAge(Duration.ZERO).build();
    }

    /** Pasó la mitad de la vida del token: toca renovarlo. */
    public boolean debeRenovarse(Jwt token) {
        Instant emitido = token.getIssuedAt();
        Instant vence = token.getExpiresAt();
        if (emitido == null || vence == null) {
            return false;
        }
        Instant mitad = emitido.plus(Duration.between(emitido, vence).dividedBy(2));
        return !reloj.instant().isBefore(mitad);
    }

    private ResponseCookie.ResponseCookieBuilder base(String valor) {
        return ResponseCookie.from(PropiedadesSeguridad.NOMBRE_COOKIE, valor)
                .httpOnly(true)
                .secure(propiedades.cookieSegura())
                .sameSite("Lax")
                .path("/");
    }
}
