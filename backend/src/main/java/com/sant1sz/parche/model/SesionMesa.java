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

/**
 * Visita de un grupo a una mesa. La base garantiza que haya a lo sumo una sesión no cerrada
 * por mesa y que la mesa sea del mismo negocio.
 */
@Entity
@Table(name = "sesion_mesa")
public class SesionMesa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "id_negocio", nullable = false)
    private Long idNegocio;

    @Column(name = "id_mesa", nullable = false)
    private Long idMesa;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoSesion estado = EstadoSesion.ABIERTA;

    @Column(name = "abierta_en", nullable = false)
    private Instant abiertaEn;

    @Column(name = "cuenta_pedida_en")
    private Instant cuentaPedidaEn;

    @Column(name = "cerrada_en")
    private Instant cerradaEn;

    @Column(name = "cerrada_por")
    private Long cerradaPor;

    protected SesionMesa() {
    }

    public SesionMesa(Long idNegocio, Long idMesa) {
        this.idNegocio = idNegocio;
        this.idMesa = idMesa;
        this.abiertaEn = Instant.now();
    }

    public void pedirCuenta() {
        if (estado != EstadoSesion.ABIERTA) {
            throw new IllegalStateException("Solo se puede pedir la cuenta de una sesión abierta.");
        }
        estado = EstadoSesion.CUENTA_PEDIDA;
        cuentaPedidaEn = Instant.now();
    }

    public void cerrar(Long idUsuario) {
        if (estado == EstadoSesion.CERRADA) {
            throw new IllegalStateException("La sesión ya está cerrada.");
        }
        estado = EstadoSesion.CERRADA;
        cerradaEn = Instant.now();
        cerradaPor = idUsuario;
    }

    public Long getId() {
        return id;
    }

    public Long getIdNegocio() {
        return idNegocio;
    }

    public Long getIdMesa() {
        return idMesa;
    }

    public EstadoSesion getEstado() {
        return estado;
    }

    public Instant getAbiertaEn() {
        return abiertaEn;
    }

    public Instant getCuentaPedidaEn() {
        return cuentaPedidaEn;
    }

    public Instant getCerradaEn() {
        return cerradaEn;
    }

    public Long getCerradaPor() {
        return cerradaPor;
    }
}
