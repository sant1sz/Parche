package com.sant1sz.parche.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;

/** Un envío a la cocina de un comensal. Sus ítems son los que tienen este pedido. */
@Entity
@Table(name = "pedido")
public class Pedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "id_negocio", nullable = false)
    private Long idNegocio;

    @Column(name = "id_sesion", nullable = false)
    private Long idSesion;

    @Column(name = "id_comensal", nullable = false)
    private Long idComensal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoPedido estado = EstadoPedido.RECIBIDO;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "en_preparacion_en")
    private Instant enPreparacionEn;

    @Column(name = "listo_en")
    private Instant listoEn;

    @Column(name = "entregado_en")
    private Instant entregadoEn;

    @Column(name = "cancelado_en")
    private Instant canceladoEn;

    /** El mesero que pidió por la persona (V7). Nulo si lo pidió ella desde su celular. */
    @Column(name = "pedido_por")
    private Long pedidoPor;

    /** Cuándo la cocina tocó "Entendido" en la cancelación (V4). */
    @Column(name = "cancelacion_vista_en")
    private Instant cancelacionVistaEn;

    protected Pedido() {
    }

    public Pedido(Long idNegocio, Long idSesion, Long idComensal) {
        this(idNegocio, idSesion, idComensal, Instant.now());
    }

    public Pedido(Long idNegocio, Long idSesion, Long idComensal, Instant ahora) {
        this.idNegocio = idNegocio;
        this.idSesion = idSesion;
        this.idComensal = idComensal;
        this.creadoEn = ahora;
    }

    /** Un pedido que hace el mesero por la persona: "Lo pidió Andrés" en su celular. */
    public static Pedido delMesero(Long idNegocio, Long idSesion, Long idComensal, Long idUsuario, Instant ahora) {
        Pedido pedido = new Pedido(idNegocio, idSesion, idComensal, ahora);
        pedido.pedidoPor = Objects.requireNonNull(idUsuario, "Falta quién pide.");
        return pedido;
    }

    public Long getPedidoPor() {
        return pedidoPor;
    }

    /**
     * Cambia el estado y registra cuándo. Solo avanza: RECIBIDO → EN_PREPARACION → LISTO → ENTREGADO.
     * Se puede cancelar mientras no esté listo. ENTREGADO y CANCELADO son finales.
     */
    public void cambiarEstado(EstadoPedido nuevo) {
        cambiarEstado(nuevo, Instant.now());
    }

    public void cambiarEstado(EstadoPedido nuevo, Instant ahora) {
        if (!puedePasarA(nuevo)) {
            throw new IllegalStateException("Un pedido " + estado + " no puede pasar a " + nuevo + ".");
        }
        switch (nuevo) {
            case EN_PREPARACION -> enPreparacionEn = ahora;
            case LISTO -> listoEn = ahora;
            case ENTREGADO -> entregadoEn = ahora;
            case CANCELADO -> canceladoEn = ahora;
            case RECIBIDO -> throw new IllegalStateException("Un pedido no puede volver a RECIBIDO.");
        }
        estado = nuevo;
    }

    public boolean puedePasarA(EstadoPedido nuevo) {
        return switch (estado) {
            case RECIBIDO -> nuevo == EstadoPedido.EN_PREPARACION || nuevo == EstadoPedido.CANCELADO;
            case EN_PREPARACION -> nuevo == EstadoPedido.LISTO || nuevo == EstadoPedido.CANCELADO;
            case LISTO -> nuevo == EstadoPedido.ENTREGADO;
            case ENTREGADO, CANCELADO -> false;
        };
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

    public EstadoPedido getEstado() {
        return estado;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public Instant getEnPreparacionEn() {
        return enPreparacionEn;
    }

    public Instant getListoEn() {
        return listoEn;
    }

    public Instant getEntregadoEn() {
        return entregadoEn;
    }

    /** La cocina vio la cancelación ("Entendido"). Solo en pedidos cancelados; la segunda vez no cambia nada. */
    public void marcarCancelacionVista(Instant ahora) {
        if (estado != EstadoPedido.CANCELADO) {
            throw new IllegalStateException("Solo se marca como vista la cancelación de un pedido cancelado.");
        }
        if (cancelacionVistaEn == null) {
            cancelacionVistaEn = ahora.isBefore(canceladoEn) ? canceladoEn : ahora;
        }
    }

    public Instant getCancelacionVistaEn() {
        return cancelacionVistaEn;
    }

    public Instant getCanceladoEn() {
        return canceladoEn;
    }
}
