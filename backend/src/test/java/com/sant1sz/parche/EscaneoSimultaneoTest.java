package com.sant1sz.parche;

import static org.assertj.core.api.Assertions.assertThat;

import com.sant1sz.parche.config.ComensalActual;
import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.config.UsuariosDemo;
import com.sant1sz.parche.dto.RetirarComensalRequest;
import com.sant1sz.parche.exception.ConflictoException;
import com.sant1sz.parche.repository.UsuarioRepository;
import com.sant1sz.parche.service.MesaService;
import com.sant1sz.parche.service.MesasPersonalService;
import com.sant1sz.parche.service.PedidosComensalService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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

    @Autowired
    private PedidosComensalService pedidos;

    private long idMesa() {
        return jdbc.queryForObject("select id from mesa where token = ?", Long.class, MESA_3);
    }

    @AfterEach
    void borrarLoCreado() {
        long idMesa = idMesa();
        String deLaMesa = "(select id from sesion_mesa where id_mesa = ?)";
        jdbc.update("delete from item_pedido where id_sesion in " + deLaMesa, idMesa);
        jdbc.update("delete from pedido where id_sesion in " + deLaMesa, idMesa);
        jdbc.update("delete from comensal where id_sesion in " + deLaMesa, idMesa);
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
            mesasPersonal.cerrar(mesero, sesion, true);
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
    @DisplayName("si un mesero confirma a alguien mientras otro lo quita, o queda quitado o el retiro pide revisar")
    void confirmarMientrasOtroQuita() throws Exception {
        MesaService.Ingreso intruso = mesas.unirse(MESA_3, "Intruso");
        long sesion = intruso.mesa().idSesion();
        long idIntruso = intruso.mesa().yo().id();
        UsuarioAutenticado mesero = mesero();

        enParalelo(List.of(
                () -> {
                    try {
                        mesasPersonal.confirmar(mesero, sesion, List.of(idIntruso), false);
                    } catch (ConflictoException e) {
                        // Si llega después del retiro, la lista cambió: es el resultado esperado.
                    }
                    return null;
                },
                () -> {
                    try {
                        mesasPersonal.retirar(mesero, sesion, idIntruso, new RetirarComensalRequest(0L, 0L, false));
                    } catch (ConflictoException e) {
                        // Si llega después de la confirmación, ya no es lo que vio el mesero: debe revisarlo.
                    }
                    return null;
                }));

        Map<String, Object> estado = jdbc.queryForMap(
                "select retirado_en is not null as retirado, confirmado_en is not null as confirmado from comensal where id = ?",
                idIntruso);
        assertThat(estado.get("retirado").equals(true) || estado.get("confirmado").equals(true))
                .as("o la confirmación no deshizo el retiro, o el retiro no pasó por encima de la confirmación")
                .isTrue();
    }

    @Test
    @DisplayName("dos toques seguidos en Pedir crean un solo pedido")
    void dobleToqueEnPedir() throws Exception {
        MesaService.Ingreso ana = mesas.unirse(MESA_3, "Ana");
        ComensalActual actual = mesas.autenticar(ana.token());
        long calentado = jdbc.queryForObject("select id from producto where nombre = 'Calentado paisa'", Long.class);
        pedidos.agregar(actual, calentado, 2, null);

        List<Callable<Object>> toques = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            toques.add(() -> {
                try {
                    pedidos.pedir(actual);
                } catch (ConflictoException e) {
                    // El segundo toque encuentra el carrito vacío.
                }
                return null;
            });
        }
        enParalelo(toques);

        assertThat(jdbc.queryForObject("select count(*) from pedido where id_comensal = ?", Integer.class, actual.idComensal()))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "select count(*) from item_pedido where id_comensal = ? and id_pedido is not null", Integer.class, actual.idComensal()))
                .isEqualTo(1);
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
