package com.sant1sz.parche.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;

/**
 * Comensal que cubre un pago. La base garantiza que un comensal quede cubierto por un solo pago
 * y que el pago y el comensal sean de la misma sesión.
 */
@Entity
@Table(name = "pago_comensal")
public class PagoComensal {

    @Embeddable
    public record Id(
            @Column(name = "id_pago", nullable = false) Long idPago,
            @Column(name = "id_comensal", nullable = false) Long idComensal) implements Serializable {
    }

    @EmbeddedId
    private Id id;

    @Column(name = "id_negocio", nullable = false)
    private Long idNegocio;

    @Column(name = "id_sesion", nullable = false)
    private Long idSesion;

    protected PagoComensal() {
    }

    /** {@code pago} ya tiene que estar guardado: su id forma parte de la llave. */
    public PagoComensal(Pago pago, Long idComensal) {
        Objects.requireNonNull(pago.getId(), "Guarda el pago antes de indicar a quién cubre.");
        Objects.requireNonNull(idComensal, "Falta el comensal que cubre el pago.");
        this.id = new Id(pago.getId(), idComensal);
        this.idNegocio = pago.getIdNegocio();
        this.idSesion = pago.getIdSesion();
    }

    public Long getIdPago() {
        return id.idPago();
    }

    public Long getIdComensal() {
        return id.idComensal();
    }

    public Long getIdNegocio() {
        return idNegocio;
    }

    public Long getIdSesion() {
        return idSesion;
    }
}
