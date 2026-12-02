package com.sant1sz.parche.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Imagen del QR de Bre-B que el negocio sube (el que le dio su banco). Una por negocio.
 * La base limita el tipo (PNG, JPEG o WebP) y el tamaño (1 MB).
 */
@Entity
@Table(name = "qr_pago")
public class QrPago {

    public static final int TAMANO_MAXIMO = 1024 * 1024;

    @Id
    @Column(name = "id_negocio")
    private Long idNegocio;

    @Column(name = "tipo_contenido", nullable = false, length = 30)
    private String tipoContenido;

    @Column(nullable = false)
    private byte[] contenido;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    protected QrPago() {
    }

    public QrPago(Long idNegocio, String tipoContenido, byte[] contenido) {
        this.idNegocio = idNegocio;
        reemplazar(tipoContenido, contenido);
    }

    public void reemplazar(String tipoContenido, byte[] contenido) {
        this.tipoContenido = tipoContenido;
        this.contenido = contenido.clone();
        this.actualizadoEn = Instant.now();
    }

    public Long getIdNegocio() {
        return idNegocio;
    }

    public String getTipoContenido() {
        return tipoContenido;
    }

    public byte[] getContenido() {
        return contenido.clone();
    }

    public Instant getActualizadoEn() {
        return actualizadoEn;
    }
}
