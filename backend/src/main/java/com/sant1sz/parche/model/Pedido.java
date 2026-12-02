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

    protected Pedido() {
    }

    public Pedido(Long idNegocio, Long idSesion, Long idComensal) {
        this.idNegocio = idNegocio;
        this.idSesion = idSesion;
        this.idComensal = idComensal;
        this.creadoEn = Instant.now();
    }

    /** Cambia el estado y registra cuándo. Las reglas de qué transición se permite van en el servicio. */
    public void cambiarEstado(EstadoPedido nuevo) {
        Instant ahora = Instant.now();
        switch (nuevo) {
            case EN_PREPARACION -> enPreparacionEn = ahora;
            case LISTO -> listoEn = ahora;
            case ENTREGADO -> entregadoEn = ahora;
            case CANCELADO -> canceladoEn = ahora;
            case RECIBIDO -> { }
        }
        estado = nuevo;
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

    public Instant getCanceladoEn() {
        return canceladoEn;
    }
}
