package com.sant1sz.parche;

import static org.assertj.core.api.Assertions.assertThat;

import com.sant1sz.parche.config.UsuariosDemo;
import com.sant1sz.parche.model.Rol;
import com.sant1sz.parche.model.Usuario;
import com.sant1sz.parche.repository.NegocioRepository;
import com.sant1sz.parche.repository.UsuarioRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

/** El personal de Café La Ceiba se crea al arrancar con el perfil demo, solo si hay contraseña. */
@DisplayName("Usuarios de la demo")
class UsuariosDemoTest extends IntegracionTest {

    private static final List<String> CORREOS =
            List.of(UsuariosDemo.CORREO_DUENO, UsuariosDemo.CORREO_MESERO, UsuariosDemo.CORREO_COCINA);

    @Autowired
    private NegocioRepository negocios;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private PasswordEncoder encoder;

    @Test
    @DisplayName("existen el dueño, el mesero y la cocina de Café La Ceiba, con la contraseña hasheada con BCrypt")
    void existen() {
        assertThat(CORREOS).allSatisfy(correo -> {
            Usuario usuario = usuarios.buscarPorCorreo(correo).orElseThrow();
            assertThat(usuario.getNegocio().getSlug()).isEqualTo(SLUG_DEMO);
            assertThat(usuario.getHashContrasena()).startsWith("{bcrypt}").doesNotContain(CONTRASENA_DEMO);
            assertThat(encoder.matches(CONTRASENA_DEMO, usuario.getHashContrasena())).isTrue();
        });
        assertThat(usuarios.buscarPorCorreo(UsuariosDemo.CORREO_DUENO).orElseThrow().getRol()).isEqualTo(Rol.DUENO);
        assertThat(usuarios.buscarPorCorreo(UsuariosDemo.CORREO_MESERO).orElseThrow().getRol()).isEqualTo(Rol.MESERO);
        assertThat(usuarios.buscarPorCorreo(UsuariosDemo.CORREO_COCINA).orElseThrow().getRol()).isEqualTo(Rol.COCINA);
    }

    @Test
    @DisplayName("sin contraseña, con una de menos de 10 caracteres o de más de 72 bytes, no se crea ningún usuario (y no falla)")
    void sinContrasenaNoCrea() {
        borrarPersonalDemo();

        correr("");
        correr("corta");
        correr("ñ".repeat(40)); // 40 caracteres, pero 80 bytes en UTF-8: más de lo que acepta BCrypt
        assertThat(CORREOS).allSatisfy(correo -> assertThat(usuarios.buscarPorCorreo(correo)).isEmpty());

        correr("una-contrasena-valida");
        assertThat(CORREOS).allSatisfy(correo -> assertThat(usuarios.buscarPorCorreo(correo)).isPresent());
    }

    @Test
    @DisplayName("si la contraseña cambia, el siguiente arranque actualiza el hash")
    void actualizaLaContrasena() {
        correr("contrasena-nueva-de-demo");
        usuarios.flush();

        Usuario dueno = usuarios.buscarPorCorreo(UsuariosDemo.CORREO_DUENO).orElseThrow();
        assertThat(encoder.matches("contrasena-nueva-de-demo", dueno.getHashContrasena())).isTrue();
        assertThat(encoder.matches(CONTRASENA_DEMO, dueno.getHashContrasena())).isFalse();
        assertThat(usuarios.findAll().stream().filter(u -> CORREOS.contains(u.getCorreo())).count())
                .as("no duplica usuarios")
                .isEqualTo(3);
    }

    private void correr(String contrasena) {
        new UsuariosDemo(negocios, usuarios, encoder, contrasena).run(new DefaultApplicationArguments());
        usuarios.flush();
    }

    private void borrarPersonalDemo() {
        jdbc.update("delete from usuario where correo in (?, ?, ?)", CORREOS.toArray());
    }
}
