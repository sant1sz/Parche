package com.sant1sz.parche.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Producto elegido por un comensal. Sin pedido ({@code idPedido == null}) está en su carrito;
 * al enviar se le asigna el pedido. Guarda el nombre y el precio del momento, en pesos.
 */
@Entity
@Table(name = "item_pedido")
public class ItemPedido {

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
        this.idNegocio = idNegocio;
        this.idSesion = idSesion;
        this.idComensal = idComensal;
        this.idProducto = producto.getId();
        this.nombreProducto = producto.getNombre();
        this.precioUnitario = producto.getPrecio();
        this.cantidad = cantidad;
        this.nota = nota;
        this.creadoEn = Instant.now();
    }

    public boolean enCarrito() {
        return idPedido == null;
    }

    /** Pasa el ítem del carrito al pedido, con el precio vigente del producto en ese momento. */
    public void enviar(Long idPedido, long precioVigente) {
        if (!enCarrito()) {
            throw new IllegalStateException("El ítem ya fue enviado.");
        }
        this.idPedido = idPedido;
        this.precioUnitario = precioVigente;
    }

    public void cambiarCantidad(short cantidad) {
        if (!enCarrito()) {
            throw new IllegalStateException("No se puede cambiar un ítem ya enviado.");
        }
        this.cantidad = cantidad;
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
