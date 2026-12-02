package com.sant1sz.parche;

import static org.assertj.core.api.Assertions.assertThat;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.config.UsuariosDemo;
import com.sant1sz.parche.exception.ConflictoException;
import com.sant1sz.parche.repository.UsuarioRepository;
import com.sant1sz.parche.service.MesaService;
import com.sant1sz.parche.service.MesasPersonalService;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Operaciones simultáneas sobre una misma mesa. Corren fuera de la transacción de la prueba, con
 * transacciones reales en paralelo, y borran lo que crean al terminar.
 */
@DisplayName("Operaciones simultáneas sobre una mesa")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class EscaneoSimultaneoTest extends IntegracionTest {

    /** Mesa 3 de Café La Ceiba (db/demo/R__demo_cafe_la_ceiba.sql). */
    private static final String MESA_3 = "gyRfWDrysC8mEc4TVw7h5g";
    private static final int PERSONAS = 10;

    @Autowired
    private MesaService mesas;

    @Autowired
    private MesasPersonalService mesasPersonal;

    @Autowired
    private UsuarioRepository usuarios;

    private long idMesa() {
        return jdbc.queryForObject("select id from mesa where token = ?", Long.class, MESA_3);
    }

    @AfterEach
    void borrarLoCreado() {
        long idMesa = idMesa();
        jdbc.update("delete from comensal where id_sesion in (select id from sesion_mesa where id_mesa = ?)", idMesa);
        jdbc.update("delete from sesion_mesa where id_mesa = ?", idMesa);
    }

    @Test
    @DisplayName("10 personas a la vez: una sola sesión y cada una con su propio orden de llegada")
    void unaSolaSesion() throws Exception {
        List<Callable<Object>> tareas = new ArrayList<>();
        for (int i = 1; i <= PERSONAS; i++) {
            String nombre = "Persona " + i;
            tareas.add(() -> mesas.unirse(MESA_3, nombre));
        }
        enParalelo(tareas);

        assertThat(jdbc.queryForObject("select count(*) from sesion_mesa where id_mesa = ?", Integer.class, idMesa()))
                .isEqualTo(1);
        assertThat(jdbc.queryForList("""
                select c.orden from comensal c join sesion_mesa s on s.id = c.id_sesion
                where s.id_mesa = ? order by c.orden
                """, Integer.class, idMesa()))
                .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
    }

    @RepeatedTest(5)
    @DisplayName("si el mesero cierra la mesa mientras otros entran, la mesa queda cerrada")
    void cerrarMientrasOtrosEntran() throws Exception {
        long sesion = mesas.unirse(MESA_3, "Ana").mesa().idSesion();
        UsuarioAutenticado mesero = mesero();

        List<Callable<Object>> tareas = new ArrayList<>();
        tareas.add(() -> {
            mesasPersonal.cerrar(mesero, sesion);
            return null;
        });
        for (int i = 1; i < PERSONAS; i++) {
            String nombre = "Llega " + i;
            tareas.add(() -> mesas.unirse(MESA_3, nombre));
        }
        enParalelo(tareas);

        assertThat(jdbc.queryForMap("select estado, motivo_cierre from sesion_mesa where id = ?", sesion))
                .as("nadie la vuelve a abrir")
                .containsEntry("estado", "CERRADA")
                .containsEntry("motivo_cierre", "MESERO");
    }

    @RepeatedTest(5)
    @DisplayName("si un mesero confirma a alguien mientras otro lo quita, queda quitado")
    void confirmarMientrasOtroQuita() throws Exception {
        MesaService.Ingreso intruso = mesas.unirse(MESA_3, "Intruso");
        long sesion = intruso.mesa().idSesion();
        long idIntruso = intruso.mesa().yo().id();
        UsuarioAutenticado mesero = mesero();

        enParalelo(List.of(
                () -> {
                    try {
                        mesasPersonal.confirmar(mesero, sesion, List.of(idIntruso));
                    } catch (ConflictoException e) {
                        // Si llega después del retiro, la lista cambió: es el resultado esperado.
                    }
                    return null;
                },
                () -> mesasPersonal.retirar(mesero, sesion, idIntruso)));

        assertThat(jdbc.queryForObject("select retirado_en is not null from comensal where id = ?", Boolean.class, idIntruso))
                .as("la confirmación no deshace el retiro")
                .isTrue();
    }

    private UsuarioAutenticado mesero() {
        return UsuarioAutenticado.de(usuarios.buscarPorCorreo(UsuariosDemo.CORREO_MESERO).orElseThrow());
    }

    /** Lanza todas las tareas al mismo tiempo y espera a que terminen. Falla si alguna falla. */
    private static void enParalelo(List<Callable<Object>> tareas) throws Exception {
        CountDownLatch salida = new CountDownLatch(1);
        try (ExecutorService ejecutor = Executors.newFixedThreadPool(tareas.size())) {
            List<Future<Object>> futuros = new ArrayList<>();
            for (Callable<Object> tarea : tareas) {
                futuros.add(ejecutor.submit(() -> {
                    salida.await();
                    return tarea.call();
                }));
            }
            salida.countDown();
            for (Future<Object> futuro : futuros) {
                futuro.get(30, TimeUnit.SECONDS);
            }
        }
    }
}
