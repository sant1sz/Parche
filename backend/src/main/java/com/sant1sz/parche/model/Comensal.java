package com.sant1sz.parche.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Persona de una mesa. En la fase 1 es anónima: su navegador guarda un token y aquí solo queda
 * el hash SHA-256 en hexadecimal. {@code orden} (1, 2, 3...) define su color en la interfaz.
 */
@Entity
@Table(name = "comensal")
public class Comensal {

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

    @Column(name = "token_hash", nullable = false, length = 64, unique = true)
    private String tokenHash;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    protected Comensal() {
    }

    public Comensal(Long idNegocio, Long idSesion, String nombre, short orden, String tokenHash) {
        this.idNegocio = idNegocio;
        this.idSesion = idSesion;
        this.nombre = nombre;
        this.orden = orden;
        this.tokenHash = tokenHash;
        this.creadoEn = Instant.now();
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
}
