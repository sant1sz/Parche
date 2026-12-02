package com.sant1sz.parche.service;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.exception.CredencialesInvalidasException;
import com.sant1sz.parche.model.Usuario;
import com.sant1sz.parche.repository.UsuarioRepository;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ingreso del personal con correo y contraseña. Correo inexistente, contraseña incorrecta y usuario
 * (o negocio) inactivo responden igual y tardan lo mismo, para no revelar qué correos existen.
 */
@Service
public class ServicioIngreso {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final LimitadorIntentos limitador;
    /** Hash de relleno: se compara contra él cuando el correo no existe, para igualar el tiempo. */
    private final String hashDeRelleno;

    public ServicioIngreso(UsuarioRepository usuarios, PasswordEncoder encoder, LimitadorIntentos limitador) {
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.limitador = limitador;
        this.hashDeRelleno = encoder.encode(UUID.randomUUID().toString());
    }

    @Transactional(readOnly = true)
    public UsuarioAutenticado ingresar(String correo, String contrasena, String ip) {
        String correoNormalizado = normalizar(correo);
        // El intento se cuenta antes de comprobar la contraseña (ver LimitadorIntentos).
        LimitadorIntentos.Reserva intento = limitador.reservar(correoNormalizado, ip);

        Optional<Usuario> encontrado = usuarios.buscarPorCorreo(correoNormalizado);
        boolean contrasenaCorrecta = coincide(contrasena, encontrado.map(Usuario::getHashContrasena).orElse(hashDeRelleno));
        boolean valido = contrasenaCorrecta
                && encontrado.isPresent()
                && encontrado.get().isActivo()
                && encontrado.get().getNegocio().isActivo();

        if (!valido) {
            throw new CredencialesInvalidasException();
        }
        limitador.liberar(intento);
        return UsuarioAutenticado.de(encontrado.get());
    }

    public static String normalizar(String correo) {
        return correo == null ? "" : correo.trim().toLowerCase(Locale.ROOT);
    }

    private boolean coincide(String contrasena, String hash) {
        try {
            return encoder.matches(contrasena, hash);
        } catch (IllegalArgumentException e) {
            // BCrypt rechaza contraseñas de más de 72 bytes: no puede ser la correcta.
            return false;
        }
    }
}
