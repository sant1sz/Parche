package com.sant1sz.parche;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Restricciones de la migración V2: sesiones, comensales, pedidos, ítems y QR de pago. */
@DisplayName("Esquema de pedidos (V2)")
class EsquemaPedidosTest extends IntegracionTest {

    private DatosDePrueba d;
    private long negocio;
    private long mesa;
    private long sesion;
    private long ana;

    @BeforeEach
    void preparar() {
        d = datos();
        negocio = d.negocio();
        mesa = d.mesa(negocio, 1);
        sesion = d.sesion(negocio, mesa);
        ana = d.comensal(negocio, sesion, "Ana", 1);
    }

    @Nested
    @DisplayName("sesiones de mesa")
    class Sesiones {

        @Test
        @DisplayName("una mesa no puede tener dos sesiones sin cerrar")
        void unaSesionActivaPorMesa() {
            assertThat(falla(() -> d.sesion(negocio, mesa)))
                    .hasMessageContaining("uq_sesion_mesa_una_activa_por_mesa");

            jdbc.update("update sesion_mesa set estado = 'CERRADA', cerrada_en = now(), motivo_cierre = 'INACTIVIDAD' where id = ?", sesion);
            long nueva = d.sesion(negocio, mesa);
            assertThat(nueva).isNotEqualTo(sesion);

            // Otra mesa del mismo negocio puede tener su propia sesión.
            d.sesion(negocio, d.mesa(negocio, 2));
        }

        @Test
        @DisplayName("la mesa tiene que ser del mismo negocio")
        void mesaDeOtroNegocio() {
            long otroNegocio = d.negocio();
            long mesaAjena = d.mesa(otroNegocio, 1);
            assertThat(falla(() -> d.sesion(negocio, mesaAjena))).hasMessageContaining("fk_sesion_mesa_mesa");
        }

        @Test
        @DisplayName("una sesión cerrada necesita la fecha y el motivo del cierre")
        void cerradaSinFecha() {
            assertThat(falla(() -> jdbc.update(
                    "update sesion_mesa set estado = 'CERRADA', motivo_cierre = 'MESERO' where id = ?", sesion)))
                    .hasMessageContaining("ck_sesion_mesa_cerrada");
            assertThat(falla(() -> jdbc.update(
                    "update sesion_mesa set estado = 'CERRADA', cerrada_en = now() where id = ?", sesion)))
                    .as("y el motivo del cierre")
                    .hasMessageContaining("ck_sesion_mesa_cerrada_con_motivo");
        }

        @Test
        @DisplayName("solo un mesero del mismo negocio puede cerrar la sesión")
        void cierraUsuarioDeOtroNegocio() {
            long meseroAjeno = d.usuario(d.negocio());
            assertThat(falla(() -> jdbc.update(
                    "update sesion_mesa set estado = 'CERRADA', cerrada_en = now(), motivo_cierre = 'MESERO', cerrada_por = ? where id = ?",
                    meseroAjeno, sesion)))
                    .hasMessageContaining("fk_sesion_mesa_cerrada_por");
        }
    }

    @Nested
    @DisplayName("comensales")
    class Comensales {

        @Test
        @DisplayName("el orden no se repite dentro de una sesión")
        void ordenUnicoPorSesion() {
            assertThat(falla(() -> d.comensal(negocio, sesion, "Beto", 1)))
                    .hasMessageContaining("uq_comensal_sesion_orden");
            d.comensal(negocio, sesion, "Beto", 2);
        }

        @Test
        @DisplayName("solo se guarda el hash SHA-256 del token, en hexadecimal")
        void tokenHashValido() {
            assertThat(falla(() -> jdbc.update("""
                    insert into comensal (id_negocio, id_sesion, nombre, orden, token_hash)
                    values (?, ?, 'Beto', 2, 'token-en-claro')
                    """, negocio, sesion)))
                    .hasMessageContaining("ck_comensal_token_hash");
        }

        @Test
        @DisplayName("la sesión tiene que ser del mismo negocio")
        void sesionDeOtroNegocio() {
            long otroNegocio = d.negocio();
            assertThat(falla(() -> d.comensal(otroNegocio, sesion, "Beto", 2)))
                    .hasMessageContaining("fk_comensal_sesion");
        }
    }

    @Nested
    @DisplayName("pedidos e ítems")
    class PedidosEItems {

        @Test
        @DisplayName("un ítem pasa del carrito (sin pedido) a un pedido de la misma sesión")
        void delCarritoAlPedido() {
            long producto = d.producto(negocio, 18_000);
            long item = d.item(negocio, sesion, ana, producto, null, 18_000, 2);
            long pedido = d.pedido(negocio, sesion, ana);
            jdbc.update("update item_pedido set id_pedido = ? where id = ?", pedido, item);

            assertThat(jdbc.queryForObject("select id_pedido from item_pedido where id = ?", Long.class, item))
                    .isEqualTo(pedido);
        }

        @Test
        @DisplayName("el producto tiene que ser del mismo negocio")
        void productoDeOtroNegocio() {
            long productoAjeno = d.producto(d.negocio(), 5_000);
            assertThat(falla(() -> d.item(negocio, sesion, ana, productoAjeno, null, 5_000, 1)))
                    .hasMessageContaining("fk_item_pedido_producto");
        }

        @Test
        @DisplayName("el comensal del ítem y del pedido tiene que ser de la misma sesión")
        void comensalDeOtraSesion() {
            long otraSesion = d.sesion(negocio, d.mesa(negocio, 2));
            long beto = d.comensal(negocio, otraSesion, "Beto", 1);
            long producto = d.producto(negocio, 5_000);

            assertThat(falla(() -> d.item(negocio, sesion, beto, producto, null, 5_000, 1)))
                    .hasMessageContaining("fk_item_pedido_comensal");
            assertThat(falla(() -> d.pedido(negocio, sesion, beto)))
                    .hasMessageContaining("fk_pedido_comensal");
        }

        @Test
        @DisplayName("un ítem no puede ir en el pedido de otra mesa")
        void pedidoDeOtraSesion() {
            long otraSesion = d.sesion(negocio, d.mesa(negocio, 2));
            long pedidoAjeno = d.pedido(negocio, otraSesion, d.comensal(negocio, otraSesion, "Beto", 1));
            long producto = d.producto(negocio, 5_000);

            assertThat(falla(() -> d.item(negocio, sesion, ana, producto, pedidoAjeno, 5_000, 1)))
                    .hasMessageContaining("fk_item_pedido_pedido");
        }

        @Test
        @DisplayName("un ítem no puede ir en el pedido de otro comensal de la misma mesa")
        void pedidoDeOtroComensal() {
            long beto = d.comensal(negocio, sesion, "Beto", 2);
            long producto = d.producto(negocio, 12_000);
            long itemDeBeto = d.item(negocio, sesion, beto, producto, null, 12_000, 1);
            long pedidoDeAna = d.pedido(negocio, sesion, ana);

            assertThat(falla(() -> jdbc.update(
                    "update item_pedido set id_pedido = ? where id = ?", pedidoDeAna, itemDeBeto)))
                    .hasMessageContaining("fk_item_pedido_pedido");
            assertThat(falla(() -> d.item(negocio, sesion, beto, producto, pedidoDeAna, 12_000, 1)))
                    .hasMessageContaining("fk_item_pedido_pedido");
        }

        @Test
        @DisplayName("la cantidad va de 1 a 50 y el precio no es negativo")
        void cantidadYPrecio() {
            long producto = d.producto(negocio, 5_000);
            assertThat(falla(() -> d.item(negocio, sesion, ana, producto, null, 5_000, 0)))
                    .hasMessageContaining("ck_item_pedido_cantidad");
            assertThat(falla(() -> d.item(negocio, sesion, ana, producto, null, 5_000, 51)))
                    .hasMessageContaining("ck_item_pedido_cantidad");
            assertThat(falla(() -> d.item(negocio, sesion, ana, producto, null, -1, 1)))
                    .hasMessageContaining("ck_item_pedido_precio");
        }

        @Test
        @DisplayName("un pedido listo necesita la hora en que quedó listo")
        void estadoConFecha() {
            long pedido = d.pedido(negocio, sesion, ana);
            assertThat(falla(() -> jdbc.update("update pedido set estado = 'LISTO' where id = ?", pedido)))
                    .hasMessageContaining("ck_pedido_listo");
            jdbc.update("update pedido set estado = 'LISTO', listo_en = now() where id = ?", pedido);
        }
    }

    @Nested
    @DisplayName("negocio y QR de Bre-B")
    class NegocioYQr {

        @Test
        @DisplayName("el tema solo puede ser noche o dia, y por defecto es noche")
        void tema() {
            assertThat(jdbc.queryForObject("select tema from negocio where id = ?", String.class, negocio))
                    .isEqualTo("noche");
            jdbc.update("update negocio set tema = 'dia' where id = ?", negocio);
            assertThat(falla(() -> jdbc.update("update negocio set tema = 'tarde' where id = ?", negocio)))
                    .hasMessageContaining("ck_negocio_tema");
        }

        @Test
        @DisplayName("el QR acepta PNG, JPEG o WebP de hasta 1 MB")
        void qrTipoYTamano() {
            String insertar = "insert into qr_pago (id_negocio, tipo_contenido, contenido) values (?, ?, ?)";

            assertThat(falla(() -> jdbc.update(insertar, negocio, "image/png", new byte[1024 * 1024 + 1])))
                    .hasMessageContaining("ck_qr_pago_tamano");
            assertThat(falla(() -> jdbc.update(insertar, negocio, "image/png", new byte[0])))
                    .hasMessageContaining("ck_qr_pago_tamano");
            assertThat(falla(() -> jdbc.update(insertar, negocio, "image/gif", new byte[10])))
                    .hasMessageContaining("ck_qr_pago_tipo");

            jdbc.update(insertar, negocio, "image/webp", new byte[1024 * 1024]);
            assertThat(falla(() -> jdbc.update(insertar, negocio, "image/png", new byte[10])))
                    .as("un solo QR por negocio")
                    .hasMessageContaining("qr_pago_pkey");
        }

        @Test
        @DisplayName("Café La Ceiba (demo) no tiene llave de Bre-B ni QR")
        void demoSinBreb() {
            long demo = idCafeLaCeiba();
            assertThat(jdbc.queryForObject("select breb_llave from negocio where id = ?", String.class, demo)).isNull();
            assertThat(jdbc.queryForObject("select count(*) from qr_pago where id_negocio = ?", Integer.class, demo))
                    .isZero();
        }
    }
}
