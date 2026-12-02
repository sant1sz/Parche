package com.sant1sz.parche;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Savepoint;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.annotation.Transactional;

/**
 * Base de las pruebas de integración: aplicación completa contra un PostgreSQL real
 * (Testcontainers), con las migraciones de Flyway y los datos demo de Café La Ceiba.
 * Cada prueba corre en una transacción que se revierte al final, así que los cambios
 * que haga sobre los datos no afectan a las demás.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@Import(TestcontainersConfiguration.class)
@Transactional
public abstract class IntegracionTest {

    protected static final String SLUG_DEMO = "cafe-la-ceiba";

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbc;

    protected long idCafeLaCeiba() {
        return jdbc.queryForObject("select id from negocio where slug = ?", Long.class, SLUG_DEMO);
    }

    protected DatosDePrueba datos() {
        return new DatosDePrueba(jdbc);
    }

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
}
