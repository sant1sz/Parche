package com.sant1sz.parche.config;

import com.sant1sz.parche.model.Negocio;
import com.sant1sz.parche.model.Rol;
import com.sant1sz.parche.model.Usuario;
import com.sant1sz.parche.repository.NegocioRepository;
import com.sant1sz.parche.repository.UsuarioRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Perfil demo: crea el personal de Café La Ceiba (dueño, mesero y cocina) al arrancar. Las personas
 * son ficticias, como todo el negocio demo.
 *
 * <p>No va en SQL para que ninguna contraseña ni hash quede en el repositorio: la contraseña sale de
 * DEMO_CONTRASENA_PERSONAL y es la misma para los tres. Sin ella, si tiene menos de 10 caracteres o
 * si pasa de 72 bytes (el límite de BCrypt), no se crea ninguno y el log dice por qué: el backend
 * arranca igual.
 * Si la variable cambia, el siguiente arranque actualiza el hash. Los correos usan el dominio
 * reservado .example, que nunca existirá.
 */
@Component
@Profile("demo")
public class UsuariosDemo implements ApplicationRunner {

    public static final String SLUG_NEGOCIO = "cafe-la-ceiba";
    public static final String CORREO_DUENO = "dueno@cafelaceiba.example";
    public static final String CORREO_MESERO = "mesero@cafelaceiba.example";
    public static final String CORREO_COCINA = "cocina@cafelaceiba.example";
    public static final int LONGITUD_MINIMA = 10;
    public static final int BYTES_MAXIMOS = 72;

    private static final Logger log = LoggerFactory.getLogger(UsuariosDemo.class);

    private record Persona(String correo, String nombre, Rol rol) {
    }

    private static final List<Persona> PERSONAL = List.of(
            new Persona(CORREO_DUENO, "Laura Restrepo", Rol.DUENO),
            new Persona(CORREO_MESERO, "Andrés Gómez", Rol.MESERO),
            new Persona(CORREO_COCINA, "Camila Arango", Rol.COCINA));

    private final NegocioRepository negocios;
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final String contrasena;

    public UsuariosDemo(
            NegocioRepository negocios,
            UsuarioRepository usuarios,
            PasswordEncoder encoder,
            @Value("${parche.demo.contrasena-personal:}") String contrasena) {
        this.negocios = negocios;
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.contrasena = contrasena;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (contrasena == null || contrasena.isBlank()) {
            log.warn("Perfil demo sin DEMO_CONTRASENA_PERSONAL: no se crean usuarios del personal de la demo.");
            return;
        }
        if (contrasena.length() < LONGITUD_MINIMA) {
            log.warn("DEMO_CONTRASENA_PERSONAL tiene menos de {} caracteres: no se crean usuarios de la demo.",
                    LONGITUD_MINIMA);
            return;
        }
        if (contrasena.getBytes(StandardCharsets.UTF_8).length > BYTES_MAXIMOS) {
            // BCrypt solo usa los primeros 72 bytes y Spring rechaza contraseñas más largas.
            log.warn("DEMO_CONTRASENA_PERSONAL pasa de {} bytes (UTF-8): no se crean usuarios de la demo.",
                    BYTES_MAXIMOS);
            return;
        }
        Optional<Negocio> negocio = negocios.findBySlug(SLUG_NEGOCIO);
        if (negocio.isEmpty()) {
            log.warn("No existe el negocio demo '{}': no se crean usuarios de la demo.", SLUG_NEGOCIO);
            return;
        }
        for (Persona persona : PERSONAL) {
            usuarios.buscarPorCorreo(persona.correo()).ifPresentOrElse(
                    existente -> {
                        if (!encoder.matches(contrasena, existente.getHashContrasena())) {
                            existente.cambiarHashContrasena(encoder.encode(contrasena));
                        }
                        existente.cambiarNombre(persona.nombre());
                        existente.cambiarRol(persona.rol());
                    },
                    () -> usuarios.save(new Usuario(
                            negocio.get(), persona.nombre(), persona.correo(), encoder.encode(contrasena), persona.rol())));
        }
        log.info("Personal de la demo listo: {}, {} y {}.", CORREO_DUENO, CORREO_MESERO, CORREO_COCINA);
    }
}
