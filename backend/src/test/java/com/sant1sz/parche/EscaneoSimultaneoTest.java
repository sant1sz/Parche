package com.sant1sz.parche;

import static org.assertj.core.api.Assertions.assertThat;

import com.sant1sz.parche.service.MesaService;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Varias personas escanean la misma mesa al mismo tiempo. Corre fuera de la transacción de la prueba,
 * con transacciones reales en paralelo, y borra lo que crea al terminar.
 */
@DisplayName("Escaneos simultáneos de una mesa")
class EscaneoSimultaneoTest extends IntegracionTest {

    /** Mesa 3 de Café La Ceiba (db/demo/R__demo_cafe_la_ceiba.sql). */
    private static final String MESA_3 = "gyRfWDrysC8mEc4TVw7h5g";
    private static final int PERSONAS = 10;

    @Autowired
    private MesaService mesas;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("10 personas a la vez: una sola sesión y cada una con su propio orden de llegada")
    void unaSolaSesion() throws Exception {
        long idMesa = jdbc.queryForObject("select id from mesa where token = ?", Long.class, MESA_3);
        try {
            CountDownLatch salida = new CountDownLatch(1);
            try (ExecutorService ejecutor = Executors.newFixedThreadPool(PERSONAS)) {
                List<Future<MesaService.Ingreso>> ingresos = new ArrayList<>();
                for (int i = 1; i <= PERSONAS; i++) {
                    String nombre = "Persona " + i;
                    ingresos.add(ejecutor.submit(() -> {
                        salida.await();
                        return mesas.unirse(MESA_3, nombre);
                    }));
                }
                salida.countDown();
                for (Future<MesaService.Ingreso> ingreso : ingresos) {
                    ingreso.get(30, TimeUnit.SECONDS);
                }
            }

            assertThat(jdbc.queryForObject("select count(*) from sesion_mesa where id_mesa = ?", Integer.class, idMesa))
                    .isEqualTo(1);
            assertThat(jdbc.queryForList("""
                    select c.orden from comensal c join sesion_mesa s on s.id = c.id_sesion
                    where s.id_mesa = ? order by c.orden
                    """, Integer.class, idMesa))
                    .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        } finally {
            jdbc.update("delete from comensal where id_sesion in (select id from sesion_mesa where id_mesa = ?)", idMesa);
            jdbc.update("delete from sesion_mesa where id_mesa = ?", idMesa);
        }
    }
}
