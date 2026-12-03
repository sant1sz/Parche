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

/**
 * Pago de un comensal ({@code idComensalPagador}). Puede cubrir a uno o varios comensales de la
 * misma sesión ({@link PagoComensal}). Montos en pesos; la propina es voluntaria y va aparte.
 */
@Entity
@Table(name = "pago")
public class Pago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "id_negocio", nullable = false)
    private Long idNegocio;

    @Column(name = "id_sesion", nullable = false)
    private Long idSesion;

    @Column(name = "id_comensal_pagador", nullable = false)
    private Long idComensalPagador;

    @Column(nullable = false)
    private long monto;

    @Column(nullable = false)
    private long propina;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MetodoPago metodo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoPago estado;

    @Column(name = "avisado_en")
    private Instant avisadoEn;

    @Column(name = "confirmado_en")
    private Instant confirmadoEn;

    @Column(name = "confirmado_por")
    private Long confirmadoPor;

    protected Pago() {
    }

    private Pago(Long idNegocio, Long idSesion, Long idComensalPagador, long monto, long propina, MetodoPago metodo) {
        this.idNegocio = idNegocio;
        this.idSesion = idSesion;
        this.idComensalPagador = idComensalPagador;
        this.monto = monto;
        this.propina = propina;
        this.metodo = metodo;
    }

    /** El comensal avisa que ya pagó (por ejemplo, con Bre-B). Falta que el mesero lo confirme. */
    public static Pago avisado(Long idNegocio, Long idSesion, Long idPagador, long monto, long propina, MetodoPago metodo) {
        return avisado(idNegocio, idSesion, idPagador, monto, propina, metodo, Instant.now());
    }

    public static Pago avisado(
            Long idNegocio, Long idSesion, Long idPagador, long monto, long propina, MetodoPago metodo, Instant ahora) {
        Pago pago = new Pago(idNegocio, idSesion, idPagador, monto, propina, metodo);
        pago.estado = EstadoPago.AVISADO;
        pago.avisadoEn = ahora;
        return pago;
    }

    /** El mesero registra un pago ya recibido (por ejemplo, en efectivo). */
    public static Pago confirmado(
            Long idNegocio, Long idSesion, Long idPagador, long monto, long propina, MetodoPago metodo, Long idUsuario) {
        return confirmado(idNegocio, idSesion, idPagador, monto, propina, metodo, idUsuario, Instant.now());
    }

    public static Pago confirmado(
            Long idNegocio, Long idSesion, Long idPagador, long monto, long propina, MetodoPago metodo, Long idUsuario,
            Instant ahora) {
        Pago pago = new Pago(idNegocio, idSesion, idPagador, monto, propina, metodo);
        pago.confirmar(idUsuario, ahora);
        return pago;
    }

    /** El mesero confirma el pago. No se puede confirmar dos veces: se perdería quién recibió el dinero. */
    public void confirmar(Long idUsuario) {
        confirmar(idUsuario, Instant.now());
    }

    public void confirmar(Long idUsuario, Instant ahora) {
        Objects.requireNonNull(idUsuario, "Falta el usuario que confirma el pago.");
        if (estado == EstadoPago.CONFIRMADO) {
            throw new IllegalStateException("El pago ya está confirmado.");
        }
        estado = EstadoPago.CONFIRMADO;
        confirmadoEn = ahora;
        confirmadoPor = idUsuario;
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

    public Long getIdComensalPagador() {
        return idComensalPagador;
    }

    public long getMonto() {
        return monto;
    }

    public long getPropina() {
        return propina;
    }

    public MetodoPago getMetodo() {
        return metodo;
    }

    public EstadoPago getEstado() {
        return estado;
    }

    public Instant getAvisadoEn() {
        return avisadoEn;
    }

    public Instant getConfirmadoEn() {
        return confirmadoEn;
    }

    public Long getConfirmadoPor() {
        return confirmadoPor;
    }
}
