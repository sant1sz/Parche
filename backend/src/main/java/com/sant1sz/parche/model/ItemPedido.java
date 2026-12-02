package com.sant1sz.parche.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;

/**
 * Producto elegido por un comensal. Sin pedido ({@code idPedido == null}) está en su carrito;
 * al enviar se le asigna el pedido y quedan fijos el nombre y el precio de ese momento, en pesos.
 */
@Entity
@Table(name = "item_pedido")
public class ItemPedido {

    public static final int CANTIDAD_MINIMA = 1;
    public static final int CANTIDAD_MAXIMA = 50;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "id_negocio", nullable = false)
    private Long idNegocio;

    @Column(name = "id_sesion", nullable = false)
    private Long idSesion;

    @Column(name = "id_comensal", nullable = false)
    private Long idComensal;

    @Column(name = "id_producto", nullable = false)
    private Long idProducto;

    @Column(name = "id_pedido")
    private Long idPedido;

    @Column(name = "nombre_producto", nullable = false, length = 120)
    private String nombreProducto;

    @Column(name = "precio_unitario", nullable = false)
    private long precioUnitario;

    @Column(nullable = false)
    private short cantidad;

    @Column(length = 140)
    private String nota;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    protected ItemPedido() {
    }

    public ItemPedido(Long idNegocio, Long idSesion, Long idComensal, Producto producto, short cantidad, String nota) {
        this(idNegocio, idSesion, idComensal, producto, cantidad, nota, Instant.now());
    }

    public ItemPedido(
            Long idNegocio, Long idSesion, Long idComensal, Producto producto, short cantidad, String nota, Instant ahora) {
        this.idNegocio = idNegocio;
        this.idSesion = idSesion;
        this.idComensal = idComensal;
        this.idProducto = producto.getId();
        this.nombreProducto = producto.getNombre();
        this.precioUnitario = producto.getPrecio();
        this.cantidad = validarCantidad(cantidad);
        this.nota = nota;
        this.creadoEn = ahora;
    }

    public boolean enCarrito() {
        return idPedido == null;
    }

    /**
     * Pasa el ítem del carrito al pedido. El nombre y el precio quedan fijos con los del producto en
     * el momento de enviar: es lo que se cobra, aunque el menú cambie después.
     */
    public void enviar(Long idPedido, Producto producto) {
        if (!enCarrito()) {
            throw new IllegalStateException("El ítem ya fue enviado.");
        }
        Objects.requireNonNull(idPedido, "Falta el pedido.");
        if (!producto.getId().equals(idProducto)) {
            throw new IllegalArgumentException("El producto no corresponde a este ítem.");
        }
        this.idPedido = idPedido;
        this.nombreProducto = producto.getNombre();
        this.precioUnitario = producto.getPrecio();
    }

    public void cambiarNota(String nota) {
        if (!enCarrito()) {
            throw new IllegalStateException("No se puede cambiar un ítem ya enviado.");
        }
        this.nota = nota;
    }

    public void cambiarCantidad(short cantidad) {
        if (!enCarrito()) {
            throw new IllegalStateException("No se puede cambiar un ítem ya enviado.");
        }
        this.cantidad = validarCantidad(cantidad);
    }

    private static short validarCantidad(short cantidad) {
        if (cantidad < CANTIDAD_MINIMA || cantidad > CANTIDAD_MAXIMA) {
            throw new IllegalArgumentException(
                    "La cantidad tiene que estar entre " + CANTIDAD_MINIMA + " y " + CANTIDAD_MAXIMA + ".");
        }
        return cantidad;
    }

    public long subtotal() {
        return precioUnitario * cantidad;
    }

    public Long getId() {
        return id;
    }

    public Long getIdNegocio() {
        return idNegocio;
    }

    public Long getIdSesion() {
        return idSesion;
    }

    public Long getIdComensal() {
        return idComensal;
    }

    public Long getIdProducto() {
        return idProducto;
    }

    public Long getIdPedido() {
        return idPedido;
    }

    public String getNombreProducto() {
        return nombreProducto;
    }

    public long getPrecioUnitario() {
        return precioUnitario;
    }

    public short getCantidad() {
        return cantidad;
    }

    public String getNota() {
        return nota;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }
}
