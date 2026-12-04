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

    /** El mesero que la abrió sin escaneo (V7). Nulo si la abrió el primero en escanear. */
    @Column(name = "abierta_por")
    private Long abiertaPor;

    @Column(name = "cuenta_pedida_en")
    private Instant cuentaPedidaEn;

    @Column(name = "cerrada_en")
    private Instant cerradaEn;

    @Column(name = "cerrada_por")
    private Long cerradaPor;

    /** "Dar por perdido": cuándo, quién (el dueño) y cuánto faltaba. Solo en una sesión cerrada. */
    @Column(name = "saldo_perdido_en")
    private Instant saldoPerdidoEn;

    @Column(name = "saldo_perdido_por")
    private Long saldoPerdidoPor;

    @Column(name = "saldo_perdido_monto")
    private Long saldoPerdidoMonto;

    @Enumerated(EnumType.STRING)
    @Column(name = "motivo_cierre", length = 20)
    private MotivoCierre motivoCierre;

    /** Último ingreso de un comensal o último cambio en un carrito o pedido de la sesión. */
    @Column(name = "ultima_actividad_en", nullable = false)
    private Instant ultimaActividadEn;

    protected SesionMesa() {
    }

    public SesionMesa(Long idNegocio, Long idMesa, Instant ahora) {
        this.idNegocio = idNegocio;
        this.idMesa = idMesa;
        this.abiertaEn = ahora;
        this.ultimaActividadEn = ahora;
    }

    /** Una mesa que abre el mesero sin que nadie escanee (V7). */
    public static SesionMesa abiertaPorMesero(Long idNegocio, Long idMesa, Long idUsuario, Instant ahora) {
        SesionMesa sesion = new SesionMesa(idNegocio, idMesa, ahora);
        sesion.abiertaPor = Objects.requireNonNull(idUsuario, "Falta quién abre la mesa.");
        return sesion;
    }

    public Long getAbiertaPor() {
        return abiertaPor;
    }

    public void registrarActividad(Instant ahora) {
        this.ultimaActividadEn = ahora;
    }

    public void pedirCuenta(Instant ahora) {
        if (estado != EstadoSesion.ABIERTA) {
            throw new IllegalStateException("Solo se puede pedir la cuenta de una sesión abierta.");
        }
        estado = EstadoSesion.CUENTA_PEDIDA;
        cuentaPedidaEn = ahora;
        ultimaActividadEn = ahora;
    }

    /** El mesero reabre la cuenta: la mesa vuelve a poder pedir (quien ya está cubierto, no). */
    public void reabrirCuenta(Instant ahora) {
        if (estado != EstadoSesion.CUENTA_PEDIDA) {
            throw new IllegalStateException("Solo se reabre una cuenta pedida.");
        }
        estado = EstadoSesion.ABIERTA;
        cuentaPedidaEn = null;
        ultimaActividadEn = ahora;
    }

    /** Una persona del personal cierra la mesa. */
    public void cerrar(Long idUsuario, Instant ahora) {
        Objects.requireNonNull(idUsuario, "Falta quién cierra la mesa.");
        marcarCerrada(MotivoCierre.MESERO, ahora);
        cerradaPor = idUsuario;
    }

    /** La sesión se cierra sola por inactividad (al escanear la mesa). */
    public void cerrarPorInactividad(Instant ahora) {
        marcarCerrada(MotivoCierre.INACTIVIDAD, ahora);
    }

    private void marcarCerrada(MotivoCierre motivo, Instant ahora) {
        if (estado == EstadoSesion.CERRADA) {
            throw new IllegalStateException("La sesión ya está cerrada.");
        }
        estado = EstadoSesion.CERRADA;
        cerradaEn = ahora;
        motivoCierre = motivo;
    }

    /** El dueño da por perdido lo que falta por cobrar de esta sesión cerrada: sale de "Saldos pendientes". */
    public void darSaldoPorPerdido(Long idUsuario, long monto, Instant ahora) {
        if (estado != EstadoSesion.CERRADA || saldoPerdidoEn != null || monto <= 0) {
            throw new IllegalStateException("Solo se da por perdido el saldo de una sesión cerrada, una vez.");
        }
        saldoPerdidoEn = ahora;
        saldoPerdidoPor = Objects.requireNonNull(idUsuario, "Falta quién lo da por perdido.");
        saldoPerdidoMonto = monto;
    }

    public boolean saldoPerdido() {
        return saldoPerdidoEn != null;
    }

    public Instant getSaldoPerdidoEn() {
        return saldoPerdidoEn;
    }

    public Long getSaldoPerdidoPor() {
        return saldoPerdidoPor;
    }

    public Long getSaldoPerdidoMonto() {
        return saldoPerdidoMonto;
    }

    public boolean activa() {
        return estado != EstadoSesion.CERRADA;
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

    public MotivoCierre getMotivoCierre() {
        return motivoCierre;
    }

    public Instant getUltimaActividadEn() {
        return ultimaActividadEn;
    }
}
