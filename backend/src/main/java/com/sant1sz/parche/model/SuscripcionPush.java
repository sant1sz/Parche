package com.sant1sz.parche.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Un dispositivo del personal que activó las notificaciones push. Se guarda y se renueva con una sola
 * sentencia (SuscripcionPushRepository.guardar); aquí solo se lee para enviar.
 */
@Entity
@Table(name = "suscripcion_push")
public class SuscripcionPush {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "id_negocio", nullable = false)
    private Long idNegocio;

    @Column(name = "id_usuario", nullable = false)
    private Long idUsuario;

    @Column(nullable = false, length = 1000)
    private String endpoint;

    @Column(nullable = false, length = 100)
    private String p256dh;

    @Column(nullable = false, length = 50)
    private String auth;

    @Column(name = "creada_en", nullable = false)
    private Instant creadaEn;

    @Column(name = "vista_en", nullable = false)
    private Instant vistaEn;

    protected SuscripcionPush() {
    }

    public Long getId() {
        return id;
    }

    public Long getIdNegocio() {
        return idNegocio;
    }

    public Long getIdUsuario() {
        return idUsuario;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public String getP256dh() {
        return p256dh;
    }

    public String getAuth() {
        return auth;
    }

    public Instant getCreadaEn() {
        return creadaEn;
    }

    public Instant getVistaEn() {
        return vistaEn;
    }
}
