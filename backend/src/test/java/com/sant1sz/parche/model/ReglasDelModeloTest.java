package com.sant1sz.parche.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Reglas que las entidades aplican antes de llegar a la base. Sin Spring ni base de datos. */
@DisplayName("Reglas del modelo")
class ReglasDelModeloTest {

    @Nested
    @DisplayName("pedido")
    class Pedidos {

        @Test
        @DisplayName("avanza en orden y registra la hora de cada estado")
        void avanzaEnOrden() {
            Pedido pedido = new Pedido(1L, 1L, 1L);
            pedido.cambiarEstado(EstadoPedido.EN_PREPARACION);
            pedido.cambiarEstado(EstadoPedido.LISTO);
            pedido.cambiarEstado(EstadoPedido.ENTREGADO);

            assertThat(pedido.getEstado()).isEqualTo(EstadoPedido.ENTREGADO);
            assertThat(pedido.getEnPreparacionEn()).isNotNull();
            assertThat(pedido.getListoEn()).isNotNull();
            assertThat(pedido.getEntregadoEn()).isNotNull();
            assertThat(pedido.getCanceladoEn()).isNull();
        }

        @Test
        @DisplayName("se puede cancelar antes de estar listo, no después")
        void cancelar() {
            Pedido recibido = new Pedido(1L, 1L, 1L);
            recibido.cambiarEstado(EstadoPedido.CANCELADO);
            assertThat(recibido.getCanceladoEn()).isNotNull();

            Pedido listo = new Pedido(1L, 1L, 1L);
            listo.cambiarEstado(EstadoPedido.EN_PREPARACION);
            listo.cambiarEstado(EstadoPedido.LISTO);
            assertThatThrownBy(() -> listo.cambiarEstado(EstadoPedido.CANCELADO))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("entregado y cancelado son finales, y no se salta ni se retrocede")
        void transicionesInvalidas() {
            Pedido entregado = new Pedido(1L, 1L, 1L);
            entregado.cambiarEstado(EstadoPedido.EN_PREPARACION);
            entregado.cambiarEstado(EstadoPedido.LISTO);
            entregado.cambiarEstado(EstadoPedido.ENTREGADO);
            assertThatThrownBy(() -> entregado.cambiarEstado(EstadoPedido.CANCELADO))
                    .isInstanceOf(IllegalStateException.class);

            Pedido cancelado = new Pedido(1L, 1L, 1L);
            cancelado.cambiarEstado(EstadoPedido.CANCELADO);
            assertThatThrownBy(() -> cancelado.cambiarEstado(EstadoPedido.LISTO))
                    .isInstanceOf(IllegalStateException.class);

            Pedido recibido = new Pedido(1L, 1L, 1L);
            assertThatThrownBy(() -> recibido.cambiarEstado(EstadoPedido.LISTO))
                    .as("no se salta la preparación")
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> recibido.cambiarEstado(EstadoPedido.RECIBIDO))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("pago")
    class Pagos {

        @Test
        @DisplayName("no se confirma dos veces: se conserva quién recibió el dinero")
        void confirmarDosVeces() {
            Pago pago = Pago.avisado(1L, 1L, 1L, 18_000, 0, MetodoPago.BREB);
            pago.confirmar(7L);

            assertThatThrownBy(() -> pago.confirmar(8L)).isInstanceOf(IllegalStateException.class);
            assertThat(pago.getConfirmadoPor()).isEqualTo(7L);
        }

        @Test
        @DisplayName("confirmar exige el usuario que confirma")
        void confirmarSinUsuario() {
            Pago pago = Pago.avisado(1L, 1L, 1L, 18_000, 0, MetodoPago.BREB);
            assertThatThrownBy(() -> pago.confirmar(null)).isInstanceOf(NullPointerException.class);
            assertThat(pago.getEstado()).isEqualTo(EstadoPago.AVISADO);
        }

        @Test
        @DisplayName("un pago sin guardar no puede cubrir comensales")
        void cubrirConPagoSinGuardar() {
            Pago pago = Pago.avisado(1L, 1L, 1L, 18_000, 0, MetodoPago.BREB);
            assertThatThrownBy(() -> new PagoComensal(pago, 1L))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("Guarda el pago");
        }
    }

    @Nested
    @DisplayName("ítem")
    class Items {

        @Test
        @DisplayName("la cantidad va de 1 a 50, al crearlo y al cambiarla en el carrito")
        void cantidad() {
            Producto producto = new Producto();
            ItemPedido item = new ItemPedido(1L, 1L, 1L, producto, (short) 1, null);
            item.cambiarCantidad((short) 50);

            assertThatThrownBy(() -> item.cambiarCantidad((short) 51))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("La cantidad tiene que estar entre 1 y 50.");
            assertThatThrownBy(() -> new ItemPedido(1L, 1L, 1L, producto, (short) 0, null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThat(item.getCantidad()).isEqualTo((short) 50);
        }
    }

    @Nested
    @DisplayName("QR de pago")
    class Qr {

        @Test
        @DisplayName("acepta PNG, JPEG o WebP de hasta 1 MB")
        void limites() {
            new QrPago(1L, "image/webp", new byte[QrPago.TAMANO_MAXIMO]);

            assertThatThrownBy(() -> new QrPago(1L, "image/png", new byte[QrPago.TAMANO_MAXIMO + 1]))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("La imagen del QR no puede pesar más de 1 MB.");
            assertThatThrownBy(() -> new QrPago(1L, "image/gif", new byte[10]))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("La imagen del QR tiene que ser PNG, JPEG o WebP.");
            assertThatThrownBy(() -> new QrPago(1L, "image/png", new byte[0]))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("La imagen del QR está vacía.");
        }
    }
}
