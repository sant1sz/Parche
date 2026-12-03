package com.sant1sz.parche.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Un pago que el comensal avisó y el mesero marcó como "No llegó" (V5). Solo historial: no cubre a
 * nadie. El pago original se borra para que esas partes vuelvan a "Sin pagar".
 */
@Entity
@Table(name = "pago_rechazado")
public class PagoRechazado {

    /** Un comensal que cubría el pago rechazado. */
    @Embeddable
    public record Cubierto(
            @Column(name = "id_comensal", nullable = false) Long idComensal,
            @Column(name = "id_negocio", nullable = false) Long idNegocio,
            @Column(name = "id_sesion", nullable = false) Long idSesion) {
    }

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

    @Column(name = "avisado_en", nullable = false)
    private Instant avisadoEn;

    @Column(name = "rechazado_en", nullable = false)
    private Instant rechazadoEn;

    @Column(name = "rechazado_por", nullable = false)
    private Long rechazadoPor;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "pago_rechazado_comensal", joinColumns = @JoinColumn(name = "id_pago_rechazado"))
    private List<Cubierto> cubiertos = new ArrayList<>();

    protected PagoRechazado() {
    }

    /** Copia un pago avisado (todavía sin confirmar) con los comensales que cubría. */
    public PagoRechazado(Pago pago, Collection<Long> idsComensales, Long idUsuario, Instant ahora) {
        if (pago.getEstado() != EstadoPago.AVISADO) {
            throw new IllegalStateException("Solo se rechaza un pago que nadie ha confirmado.");
        }
        Objects.requireNonNull(idUsuario, "Falta quién rechaza el pago.");
        this.idNegocio = pago.getIdNegocio();
        this.idSesion = pago.getIdSesion();
        this.idComensalPagador = pago.getIdComensalPagador();
        this.monto = pago.getMonto();
        this.propina = pago.getPropina();
        this.metodo = pago.getMetodo();
        this.avisadoEn = pago.getAvisadoEn();
        this.rechazadoEn = ahora.isBefore(pago.getAvisadoEn()) ? pago.getAvisadoEn() : ahora;
        this.rechazadoPor = idUsuario;
        idsComensales.forEach(id -> cubiertos.add(new Cubierto(id, idNegocio, idSesion)));
    }

    public Long getId() {
        return id;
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

    public Instant getAvisadoEn() {
        return avisadoEn;
    }

    public Instant getRechazadoEn() {
        return rechazadoEn;
    }

    public Long getRechazadoPor() {
        return rechazadoPor;
    }

    public List<Long> getIdsComensales() {
        return cubiertos.stream().map(Cubierto::idComensal).toList();
    }
}
