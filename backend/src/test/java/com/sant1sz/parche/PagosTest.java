package com.sant1sz.parche;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Un pago lo hace un comensal y puede cubrir a uno o varios comensales de su mesa.
 * Ana pidió $18.000, Beto $12.000 y Caro $19.000, cada uno en su propio pedido.
 */
@DisplayName("Pagos que cubren comensales")
class PagosTest extends IntegracionTest {

    private DatosDePrueba d;
    private long negocio;
    private long sesion;
    private long mesero;
    private long ana;
    private long beto;
    private long caro;

    @BeforeEach
    void preparar() {
        d = datos();
        negocio = d.negocio();
        sesion = d.sesion(negocio, d.mesa(negocio, 4));
        mesero = d.usuario(negocio);
        ana = d.comensal(negocio, sesion, "Ana", 1);
        beto = d.comensal(negocio, sesion, "Beto", 2);
        caro = d.comensal(negocio, sesion, "Caro", 3);
        pidio(ana, 18_000);
        pidio(beto, 12_000);
        pidio(caro, 19_000);
    }

    @Test
    @DisplayName("cada uno paga lo suyo")
    void cadaUnoLoSuyo() {
        cubrir(d.pago(negocio, sesion, ana, 18_000, mesero), ana);
        cubrir(d.pago(negocio, sesion, beto, 12_000, mesero), beto);
        cubrir(d.pago(negocio, sesion, caro, 19_000, mesero), caro);

        assertThat(pagadorDe(ana)).isEqualTo(ana);
        assertThat(pagadorDe(beto)).isEqualTo(beto);
        assertThat(pagadorDe(caro)).isEqualTo(caro);
        assertThat(sinPagar()).isEmpty();
    }

    @Test
    @DisplayName("uno paga lo de otro: Ana paga lo de Beto y lo suyo queda pendiente")
    void unoPagaPorOtro() {
        cubrir(d.pago(negocio, sesion, ana, 12_000, mesero), beto);

        assertThat(pagadorDe(beto)).isEqualTo(ana);
        assertThat(sinPagar()).containsExactlyInAnyOrder(ana, caro);

        cubrir(d.pago(negocio, sesion, ana, 18_000, mesero), ana);
        assertThat(sinPagar()).containsExactly(caro);
    }

    @Test
    @DisplayName("uno paga la mesa: un solo pago de Caro cubre a los tres")
    void unoPagaLaMesa() {
        long pago = d.pago(negocio, sesion, caro, 49_000, mesero);
        cubrir(pago, ana);
        cubrir(pago, beto);
        cubrir(pago, caro);

        assertThat(sinPagar()).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from pago where id_sesion = ?", Integer.class, sesion))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "select count(*) from pago_comensal where id_pago = ?", Integer.class, pago)).isEqualTo(3);
    }

    @Test
    @DisplayName("quien no pidió nada no necesita pago y no deja la mesa pendiente")
    void sinConsumoNoNecesitaPago() {
        long dani = d.comensal(negocio, sesion, "Dani", 4);

        cubrir(d.pago(negocio, sesion, ana, 18_000, mesero), ana);
        cubrir(d.pago(negocio, sesion, beto, 12_000, mesero), beto);
        cubrir(d.pago(negocio, sesion, caro, 19_000, mesero), caro);

        assertThat(sinPagar()).doesNotContain(dani).isEmpty();
        assertThat(falla(() -> d.pago(negocio, sesion, dani, 0, mesero)))
                .as("no se registran pagos de $0")
                .hasMessageContaining("ck_pago_monto");
    }

    @Test
    @DisplayName("un comensal no puede quedar cubierto por dos pagos")
    void noSePagaDosVeces() {
        cubrir(d.pago(negocio, sesion, ana, 12_000, mesero), beto);
        long otroPago = d.pago(negocio, sesion, beto, 12_000, mesero);

        assertThat(falla(() -> cubrir(otroPago, beto))).hasMessageContaining("uq_pago_comensal_comensal");
        assertThat(pagadorDe(beto)).isEqualTo(ana);
    }

    @Test
    @DisplayName("un pago no puede cubrir a un comensal de otra mesa")
    void comensalDeOtraMesa() {
        long otraSesion = d.sesion(negocio, d.mesa(negocio, 5));
        long dani = d.comensal(negocio, otraSesion, "Dani", 1);
        long pago = d.pago(negocio, sesion, ana, 10_000, mesero);

        assertThat(falla(() -> d.cubrir(negocio, sesion, pago, dani)))
                .hasMessageContaining("fk_pago_comensal_comensal");
        assertThat(falla(() -> d.cubrir(negocio, otraSesion, pago, dani)))
                .hasMessageContaining("fk_pago_comensal_pago");
    }

    @Test
    @DisplayName("el pagador es de la misma mesa y el mesero que confirma, del mismo negocio")
    void pagadorYMeseroCoherentes() {
        long otraSesion = d.sesion(negocio, d.mesa(negocio, 5));
        long dani = d.comensal(negocio, otraSesion, "Dani", 1);
        long meseroAjeno = d.usuario(d.negocio());

        assertThat(falla(() -> d.pago(negocio, sesion, dani, 10_000, mesero)))
                .hasMessageContaining("fk_pago_pagador");
        assertThat(falla(() -> d.pago(negocio, sesion, ana, 10_000, meseroAjeno)))
                .hasMessageContaining("fk_pago_confirmado_por");
    }

    @Test
    @DisplayName("un pago confirmado necesita quién y cuándo; uno avisado, cuándo")
    void estadosDelPago() {
        assertThat(falla(() -> jdbc.update("""
                insert into pago (id_negocio, id_sesion, id_comensal_pagador, monto, metodo, estado)
                values (?, ?, ?, 18000, 'BREB', 'CONFIRMADO')
                """, negocio, sesion, ana)))
                .hasMessageContaining("ck_pago_confirmado");
        assertThat(falla(() -> jdbc.update("""
                insert into pago (id_negocio, id_sesion, id_comensal_pagador, monto, metodo, estado)
                values (?, ?, ?, 18000, 'BREB', 'AVISADO')
                """, negocio, sesion, ana)))
                .hasMessageContaining("ck_pago_avisado");

        jdbc.update("""
                insert into pago (id_negocio, id_sesion, id_comensal_pagador, monto, metodo, estado, avisado_en)
                values (?, ?, ?, 18000, 'BREB', 'AVISADO', now())
                """, negocio, sesion, ana);
        assertThat(jdbc.queryForObject("select propina from pago where id_sesion = ?", Long.class, sesion))
                .as("la propina es 0 si el cliente no la elige")
                .isZero();
    }

    /** Un pedido enviado a la cocina con un ítem de ese precio. */
    private void pidio(long comensal, long precio) {
        long pedido = d.pedido(negocio, sesion, comensal);
        d.item(negocio, sesion, comensal, d.producto(negocio, precio), pedido, precio, 1);
    }

    private void cubrir(long pago, long comensal) {
        d.cubrir(negocio, sesion, pago, comensal);
    }

    private Long pagadorDe(long comensal) {
        return jdbc.queryForObject("""
                select p.id_comensal_pagador from pago_comensal pc join pago p on p.id = pc.id_pago
                where pc.id_comensal = ?
                """, Long.class, comensal);
    }

    /**
     * Comensales que todavía deben: tienen consumo enviado mayor que cero y ningún pago los cubre.
     * Es la regla con la que el bloque 9 decide si la mesa quedó pagada.
     */
    private List<Long> sinPagar() {
        return jdbc.queryForList("""
                select c.id from comensal c
                where c.id_sesion = ?
                  and (select coalesce(sum(i.precio_unitario * i.cantidad), 0) from item_pedido i
                       where i.id_comensal = c.id and i.id_pedido is not null) > 0
                  and not exists (select 1 from pago_comensal pc where pc.id_comensal = c.id)
                order by c.orden
                """, Long.class, sesion);
    }
}
