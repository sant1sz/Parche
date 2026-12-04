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
 * Un comensal llama al mesero. Mientras esté PENDIENTE o EN_CAMINO es su único llamado activo (la
 * base lo garantiza); después queda como historial.
 */
@Entity
@Table(name = "llamado")
public class Llamado {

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
    @Column(length = 20)
    private MotivoLlamado motivo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoLlamado estado;

    @Column(name = "sin_confirmar", nullable = false)
    private boolean sinConfirmar;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "recordado_en")
    private Instant recordadoEn;

    @Column(name = "en_camino_en")
    private Instant enCaminoEn;

    @Column(name = "en_camino_por")
    private Long enCaminoPor;

    @Column(name = "terminado_en")
    private Instant terminadoEn;

    @Column(name = "atendido_por")
    private Long atendidoPor;

    protected Llamado() {
    }

    public Llamado(Comensal comensal, MotivoLlamado motivo, Instant ahora) {
        this.idNegocio = comensal.getIdNegocio();
        this.idSesion = comensal.getIdSesion();
        this.idComensal = comensal.getId();
        this.motivo = motivo;
        this.estado = EstadoLlamado.PENDIENTE;
        this.sinConfirmar = !comensal.confirmado();
        this.creadoEn = ahora;
    }

    /** Pidió de nuevo con un motivo mientras nadie va: se queda el último motivo elegido. */
    public void cambiarMotivo(MotivoLlamado nuevo) {
        if (estado == EstadoLlamado.PENDIENTE && nuevo != null) {
            motivo = nuevo;
        }
    }

    /** El mesero confirmó a la persona: este llamado deja de contar en los límites de quien no está confirmado. */
    public void personaConfirmada() {
        sinConfirmar = false;
    }

    /** "Recordar al mesero": vuelve a sonar donde el mesero, sin cambiar su lugar en la lista. */
    public void recordar(Instant ahora) {
        exigirEstado(EstadoLlamado.PENDIENTE);
        recordadoEn = ahora;
    }

    /** Un mesero tocó "Voy". */
    public void enCamino(Long idUsuario, Instant ahora) {
        exigirEstado(EstadoLlamado.PENDIENTE);
        estado = EstadoLlamado.EN_CAMINO;
        enCaminoEn = ahora;
        enCaminoPor = Objects.requireNonNull(idUsuario, "Falta quién va a la mesa.");
    }

    /** Un mesero lo resolvió, haya tocado "Voy" antes o no. */
    public void atender(Long idUsuario, Instant ahora) {
        terminar(EstadoLlamado.ATENDIDO, ahora);
        atendidoPor = Objects.requireNonNull(idUsuario, "Falta quién lo atendió.");
    }

    /** "Ya no lo necesito". */
    public void cancelar(Instant ahora) {
        terminar(EstadoLlamado.CANCELADO, ahora);
    }

    /** Quitaron a la persona o se cerró la mesa. */
    public void descartar(Instant ahora) {
        terminar(EstadoLlamado.DESCARTADO, ahora);
    }

    private void terminar(EstadoLlamado nuevo, Instant ahora) {
        if (!estado.activo()) {
            throw new IllegalStateException("El llamado ya terminó.");
        }
        estado = nuevo;
        terminadoEn = ahora;
    }

    private void exigirEstado(EstadoLlamado esperado) {
        if (estado != esperado) {
            throw new IllegalStateException("El llamado está " + estado + ", no " + esperado + ".");
        }
    }

    public boolean activo() {
        return estado.activo();
    }

    /** Desde cuándo cuenta la espera para volver a recordar: el último recordatorio o el llamado. */
    public Instant ultimoAviso() {
        return recordadoEn != null ? recordadoEn : creadoEn;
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

    public MotivoLlamado getMotivo() {
        return motivo;
    }

    public EstadoLlamado getEstado() {
        return estado;
    }

    public boolean isSinConfirmar() {
        return sinConfirmar;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public Instant getRecordadoEn() {
        return recordadoEn;
    }

    public Instant getEnCaminoEn() {
        return enCaminoEn;
    }

    public Long getEnCaminoPor() {
        return enCaminoPor;
    }

    public Instant getTerminadoEn() {
        return terminadoEn;
    }

    public Long getAtendidoPor() {
        return atendidoPor;
    }
}
