package com.sant1sz.parche;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sant1sz.parche.config.PropiedadesSeguridad;
import com.sant1sz.parche.model.Negocio;
import com.sant1sz.parche.model.Rol;
import com.sant1sz.parche.model.Usuario;
import com.sant1sz.parche.repository.NegocioRepository;
import com.sant1sz.parche.repository.UsuarioRepository;
import com.sant1sz.parche.service.LimitadorIntentos;
import jakarta.servlet.http.Cookie;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Base de las pruebas de integración: aplicación completa contra un PostgreSQL real
 * (Testcontainers), con las migraciones de Flyway y los datos demo de Café La Ceiba.
 * Cada prueba corre en una transacción que se revierte al final, así que los cambios
 * que haga sobre los datos no afectan a las demás.
 *
 * <p>La clave de los JWT y la contraseña del personal de la demo se generan al azar en cada
 * ejecución: ninguna clave queda escrita en el código.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@Import({TestcontainersConfiguration.class, RelojDePrueba.Configuracion.class})
@Transactional
public abstract class IntegracionTest {

    protected static final String SLUG_DEMO = "cafe-la-ceiba";
    protected static final String CONTRASENA_DEMO = "demo-" + UUID.randomUUID();
    private static final String CLAVE_JWT = claveAleatoria();

    @DynamicPropertySource
    static void propiedadesDeSeguridad(DynamicPropertyRegistry registro) {
        registro.add("parche.seguridad.jwt-secreto", () -> CLAVE_JWT);
        registro.add("parche.seguridad.cookie-segura", () -> "true");
        registro.add("parche.demo.contrasena-personal", () -> CONTRASENA_DEMO);
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected RelojDePrueba reloj;

    @Autowired
    protected LimitadorIntentos limitador;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private NegocioRepository negocios;

    @Autowired
    private PasswordEncoder encoder;

    @AfterEach
    void reiniciarRelojYLimitador() {
        reloj.reiniciar();
        limitador.reiniciar();
    }

    protected long idCafeLaCeiba() {
        return jdbc.queryForObject("select id from negocio where slug = ?", Long.class, SLUG_DEMO);
    }

    protected DatosDePrueba datos() {
        return new DatosDePrueba(jdbc);
    }

    // ---------------------------------------------------------------------------------------------
    // Sesión del personal

    /** Hace POST /api/auth/ingresar desde la IP indicada y devuelve la respuesta, sin verificar el estado. */
    protected MvcResult intentarIngreso(String correo, String contrasena, String ip) throws Exception {
        String cuerpo = """
                {"correo": "%s", "contrasena": "%s"}
                """.formatted(correo, contrasena);
        return mockMvc.perform(post("/api/auth/ingresar")
                        .with(desdeIp(ip))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andReturn();
    }

    /** Ingresa (debe responder 200) y devuelve la cookie de sesión. */
    protected Cookie ingresar(String correo, String contrasena) throws Exception {
        MvcResult resultado = mockMvc.perform(post("/api/auth/ingresar")
                        .with(desdeIp("10.0.0.1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"correo": "%s", "contrasena": "%s"}
                                """.formatted(correo, contrasena)))
                .andExpect(status().isOk())
                .andReturn();
        return resultado.getResponse().getCookie(PropiedadesSeguridad.NOMBRE_COOKIE);
    }

    /** Cookie de sesión de una persona del personal de la demo (CONTRASENA_DEMO). */
    protected Cookie sesionDemo(String correo) throws Exception {
        return ingresar(correo, CONTRASENA_DEMO);
    }

    /** Envía la petición con esa cookie de sesión. */
    protected static RequestPostProcessor con(Cookie sesion) {
        return request -> {
            request.setCookies(sesion);
            return request;
        };
    }

    protected static RequestPostProcessor desdeIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    /** Crea un usuario con esa contraseña en un negocio nuevo de prueba. */
    protected Usuario crearUsuario(Rol rol, String contrasena) {
        long idNegocio = datos().negocio();
        Negocio negocio = negocios.findById(idNegocio).orElseThrow();
        String correo = "persona-" + UUID.randomUUID() + "@prueba.example";
        return usuarios.saveAndFlush(new Usuario(negocio, "Persona de prueba", correo, encoder.encode(contrasena), rol));
    }

    // ---------------------------------------------------------------------------------------------
    // Base de datos

    /**
     * Ejecuta {@code accion} en un savepoint y devuelve la excepción que lanzó la base. Si no falla,
     * la prueba falla. El savepoint deja la transacción de la prueba usable después del error.
     */
    protected DataIntegrityViolationException falla(Runnable accion) {
        // La misma conexión que usa la transacción de la prueba (y JdbcTemplate dentro de ella).
        Connection conexion = DataSourceUtils.getConnection(jdbc.getDataSource());
        Savepoint savepoint;
        try {
            savepoint = conexion.setSavepoint();
        } catch (SQLException e) {
            throw new IllegalStateException("No se pudo crear el savepoint", e);
        }
        try {
            accion.run();
        } catch (DataIntegrityViolationException esperada) {
            try {
                conexion.rollback(savepoint);
            } catch (SQLException e) {
                throw new IllegalStateException("No se pudo volver al savepoint", e);
            }
            return esperada;
        }
        throw new AssertionError("Se esperaba que la base rechazara la operación, pero la aceptó.");
    }

    private static String claveAleatoria() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
