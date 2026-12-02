package com.sant1sz.parche;

import static org.assertj.core.api.Assertions.assertThat;

import com.sant1sz.parche.model.Comensal;
import com.sant1sz.parche.model.EstadoPago;
import com.sant1sz.parche.model.EstadoPedido;
import com.sant1sz.parche.model.EstadoSesion;
import com.sant1sz.parche.model.ItemPedido;
import com.sant1sz.parche.model.MetodoPago;
import com.sant1sz.parche.model.Pago;
import com.sant1sz.parche.model.PagoComensal;
import com.sant1sz.parche.model.Pedido;
import com.sant1sz.parche.model.Producto;
import com.sant1sz.parche.model.QrPago;
import com.sant1sz.parche.model.SesionMesa;
import com.sant1sz.parche.model.Tema;
import com.sant1sz.parche.repository.ComensalRepository;
import com.sant1sz.parche.repository.ItemPedidoRepository;
import com.sant1sz.parche.repository.NegocioRepository;
import com.sant1sz.parche.repository.PagoComensalRepository;
import com.sant1sz.parche.repository.PagoRepository;
import com.sant1sz.parche.repository.PedidoRepository;
import com.sant1sz.parche.repository.ProductoRepository;
import com.sant1sz.parche.repository.QrPagoRepository;
import com.sant1sz.parche.repository.SesionMesaRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Las entidades JPA guardan y leen lo mismo que define la migración V2. */
@DisplayName("Mapeo JPA de pedidos y pagos")
class MapeoPedidosTest extends IntegracionTest {

    @Autowired
    private EntityManager em;

    @Autowired
    private NegocioRepository negocios;

    @Autowired
    private ProductoRepository productos;

    @Autowired
    private SesionMesaRepository sesiones;

    @Autowired
    private ComensalRepository comensales;

    @Autowired
    private ItemPedidoRepository items;

    @Autowired
    private PedidoRepository pedidos;

    @Autowired
    private PagoRepository pagos;

    @Autowired
    private PagoComensalRepository pagosComensal;

    @Autowired
    private QrPagoRepository qrs;

    @Test
    @DisplayName("una visita completa: sesión, carrito, pedido, cuenta y pago")
    void visitaCompleta() {
        DatosDePrueba d = datos();
        long negocio = d.negocio();
        long mesa = d.mesa(negocio, 7);
        long mesero = d.usuario(negocio);
        Producto calentado = productos.findById(d.producto(negocio, 18_000)).orElseThrow();

        SesionMesa sesion = sesiones.save(new SesionMesa(negocio, mesa, Instant.now()));
        Comensal ana = comensales.save(
                new Comensal(negocio, sesion.getId(), "Ana", (short) 1, DatosDePrueba.hashAleatorio(), Instant.now()));

        ItemPedido item = items.save(new ItemPedido(negocio, sesion.getId(), ana.getId(), calentado, (short) 2, "Sin chorizo"));
        assertThat(item.enCarrito()).isTrue();

        // Mientras el ítem está en el carrito, el dueño cambia el nombre y el precio del producto.
        em.flush();
        jdbc.update("update producto set nombre = 'Calentado paisa grande', precio = 21000 where id = ?",
                calentado.getId());
        em.refresh(calentado);

        Pedido pedido = pedidos.save(new Pedido(negocio, sesion.getId(), ana.getId()));
        item.enviar(pedido.getId(), calentado);
        pedido.cambiarEstado(EstadoPedido.EN_PREPARACION);
        sesion.pedirCuenta(Instant.now());

        Pago pago = pagos.save(Pago.confirmado(
                negocio, sesion.getId(), ana.getId(), item.subtotal(), 3_600, MetodoPago.EFECTIVO, mesero));
        pagosComensal.save(new PagoComensal(pago, ana.getId()));
        sesion.cerrar(mesero, Instant.now());
        em.flush();
        em.clear();

        SesionMesa leida = sesiones.findById(sesion.getId()).orElseThrow();
        assertThat(leida.getEstado()).isEqualTo(EstadoSesion.CERRADA);
        assertThat(leida.getCuentaPedidaEn()).isNotNull();
        assertThat(leida.getCerradaPor()).isEqualTo(mesero);
        assertThat(leida.getMotivoCierre()).isEqualTo(com.sant1sz.parche.model.MotivoCierre.MESERO);

        ItemPedido itemLeido = items.findById(item.getId()).orElseThrow();
        assertThat(itemLeido.getIdPedido()).isEqualTo(pedido.getId());
        assertThat(itemLeido.getNombreProducto())
                .as("al enviar quedan el nombre y el precio de ese momento, juntos")
                .isEqualTo("Calentado paisa grande");
        assertThat(itemLeido.getPrecioUnitario()).isEqualTo(21_000);
        assertThat(itemLeido.subtotal()).isEqualTo(42_000);
        assertThat(itemLeido.getNota()).isEqualTo("Sin chorizo");

        Pedido pedidoLeido = pedidos.findById(pedido.getId()).orElseThrow();
        assertThat(pedidoLeido.getEstado()).isEqualTo(EstadoPedido.EN_PREPARACION);
        assertThat(pedidoLeido.getEnPreparacionEn()).isNotNull();

        Pago pagoLeido = pagos.findById(pago.getId()).orElseThrow();
        assertThat(pagoLeido.getEstado()).isEqualTo(EstadoPago.CONFIRMADO);
        assertThat(pagoLeido.getMonto()).isEqualTo(42_000);
        assertThat(pagoLeido.getPropina()).isEqualTo(3_600);
        assertThat(pagosComensal.findById(new PagoComensal.Id(pago.getId(), ana.getId()))).isPresent();

        assertThat(comensales.findById(ana.getId()).orElseThrow().getOrden()).isEqualTo((short) 1);
    }

    @Test
    @DisplayName("el tema y los datos de Bre-B del negocio, y la imagen del QR")
    void negocioYQr() {
        assertThat(negocios.findById(idCafeLaCeiba()).orElseThrow())
                .satisfies(n -> {
                    assertThat(n.getTema()).isEqualTo(Tema.NOCHE);
                    assertThat(n.getBrebLlave()).isNull();
                    assertThat(n.getBrebTitular()).isNull();
                });

        long negocio = datos().negocio();
        jdbc.update("update negocio set tema = 'dia' where id = ?", negocio);
        byte[] imagen = {(byte) 0x89, 'P', 'N', 'G'};
        qrs.save(new QrPago(negocio, "image/png", imagen));
        em.flush();
        em.clear();

        assertThat(negocios.findById(negocio).orElseThrow().getTema()).isEqualTo(Tema.DIA);
        QrPago qr = qrs.findById(negocio).orElseThrow();
        assertThat(qr.getTipoContenido()).isEqualTo("image/png");
        assertThat(qr.getContenido()).containsExactly(imagen);
    }
}
