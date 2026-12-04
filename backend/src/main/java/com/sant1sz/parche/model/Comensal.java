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
 * Persona de una mesa. En la fase 1 es anónima: su navegador guarda un token y aquí solo queda
 * el hash SHA-256 en hexadecimal. {@code orden} (1, 2, 3...) es su orden de llegada.
 *
 * <p>Nace sin confirmar: sus pedidos no llegan a la cocina hasta que un mesero confirma que está en
 * la mesa. El mesero también puede retirarlo; desde ese momento su token deja de valer.
 *
 * <p>El mesero también puede agregar a alguien sin celular ({@link #agregadaPorMesero}): no tiene
 * token, nace confirmada y el mesero pide por ella (V7).
 */
@Entity
@Table(name = "comensal")
public class Comensal {

    public static final int LONGITUD_MAXIMA_NOMBRE = 40;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "id_negocio", nullable = false)
    private Long idNegocio;

    @Column(name = "id_sesion", nullable = false)
    private Long idSesion;

    @Column(nullable = false, length = 40)
    private String nombre;

    @Column(nullable = false)
    private short orden;

    /** Nulo si la agregó el mesero: no tiene un navegador que guarde un token. */
    @Column(name = "token_hash", length = 64, unique = true)
    private String tokenHash;

    @Column(name = "agregado_por")
    private Long agregadoPor;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "confirmado_en")
    private Instant confirmadoEn;

    @Column(name = "confirmado_por")
    private Long confirmadoPor;

    @Column(name = "retirado_en")
    private Instant retiradoEn;

    @Column(name = "retirado_por")
    private Long retiradoPor;

    protected Comensal() {
    }

    public Comensal(Long idNegocio, Long idSesion, String nombre, short orden, String tokenHash, Instant ahora) {
        this.idNegocio = idNegocio;
        this.idSesion = idSesion;
        this.nombre = nombre;
        this.orden = orden;
        this.tokenHash = tokenHash;
        this.creadoEn = ahora;
    }

    /** Alguien sin celular que el mesero agrega con su nombre: ya la vio en la mesa, así que nace confirmada. */
    public static Comensal agregadaPorMesero(Long idNegocio, Long idSesion, String nombre, short orden, Long idUsuario, Instant ahora) {
        Comensal comensal = new Comensal();
        comensal.idNegocio = idNegocio;
        comensal.idSesion = idSesion;
        comensal.nombre = nombre;
        comensal.orden = orden;
        comensal.creadoEn = ahora;
        comensal.agregadoPor = Objects.requireNonNull(idUsuario, "Falta quién la agrega.");
        comensal.confirmar(idUsuario, ahora);
        return comensal;
    }

    /** Un mesero confirma que la persona está en la mesa. Confirmar dos veces no cambia nada. */
    public void confirmar(Long idUsuario, Instant ahora) {
        Objects.requireNonNull(idUsuario, "Falta quién confirma.");
        if (retirado()) {
            throw new IllegalStateException("No se puede confirmar a alguien que ya no está en la mesa.");
        }
        if (!confirmado()) {
            confirmadoEn = ahora;
            confirmadoPor = idUsuario;
        }
    }

    /** Un mesero indica que la persona no está en la mesa. Su token deja de valer. */
    public void retirar(Long idUsuario, Instant ahora) {
        Objects.requireNonNull(idUsuario, "Falta quién retira.");
        if (!retirado()) {
            retiradoEn = ahora;
            retiradoPor = idUsuario;
        }
    }

    public boolean confirmado() {
        return confirmadoEn != null;
    }

    public boolean retirado() {
        return retiradoEn != null;
    }

    /** La agregó el mesero: no tiene celular en Parche (no llama ni paga desde su celular). */
    public boolean sinCelular() {
        return agregadoPor != null;
    }

    public Long getAgregadoPor() {
        return agregadoPor;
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

    public String getNombre() {
        return nombre;
    }

    public short getOrden() {
        return orden;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public Instant getConfirmadoEn() {
        return confirmadoEn;
    }

    public Long getConfirmadoPor() {
        return confirmadoPor;
    }

    public Instant getRetiradoEn() {
        return retiradoEn;
    }

    public Long getRetiradoPor() {
        return retiradoPor;
    }
}
