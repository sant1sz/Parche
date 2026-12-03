package com.sant1sz.parche.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Restaurante o cafetería que usa Parche. Casi todos los demás datos cuelgan de un negocio. */
@Entity
@Table(name = "negocio")
public class Negocio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(nullable = false, length = 60, unique = true)
    private String slug;

    @Column(length = 80)
    private String barrio;

    @Column(nullable = false, length = 80)
    private String ciudad;

    /** Indica que el negocio y sus datos son simulados. La interfaz debe mostrarlo como "Demo". */
    @Column(name = "es_demo", nullable = false)
    private boolean demo;

    @Column(nullable = false)
    private boolean activo = true;

    /** Tema visual del menú y la cocina. Lo elige el negocio. */
    @Column(nullable = false, length = 10)
    private Tema tema = Tema.NOCHE;

    /** Llave de Bre-B que el negocio escribe. {@code null} si no tiene (por ejemplo, la demo). */
    @Column(name = "breb_llave", length = 100)
    private String brebLlave;

    /** Titular de la llave, para que el cliente confirme a quién le paga. */
    @Column(name = "breb_titular", length = 120)
    private String brebTitular;

    protected Negocio() {
    }

    /** La llave de Bre-B y su titular. Vacíos quedan en null (el negocio no tiene). */
    public void cambiarBreb(String llave, String titular) {
        this.brebLlave = llave == null || llave.isBlank() ? null : llave.strip();
        this.brebTitular = titular == null || titular.isBlank() ? null : titular.strip();
    }

    public Tema getTema() {
        return tema;
    }

    public String getBrebLlave() {
        return brebLlave;
    }

    public String getBrebTitular() {
        return brebTitular;
    }

    public Long getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public String getSlug() {
        return slug;
    }

    public String getBarrio() {
        return barrio;
    }

    public String getCiudad() {
        return ciudad;
    }

    public boolean isDemo() {
        return demo;
    }

    public boolean isActivo() {
        return activo;
    }
}
