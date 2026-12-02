package com.sant1sz.parche.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Set;

/**
 * Imagen del QR de Bre-B que el negocio sube (el que le dio su banco). Una por negocio.
 * La base limita el tipo (PNG, JPEG o WebP) y el tamaño (1 MB).
 */
@Entity
@Table(name = "qr_pago")
public class QrPago {

    public static final int TAMANO_MAXIMO = 1024 * 1024;
    public static final Set<String> TIPOS_PERMITIDOS = Set.of("image/png", "image/jpeg", "image/webp");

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

    /** Cambia la imagen. Mismos límites que la base: PNG, JPEG o WebP, de 1 byte a 1 MB. */
    public void reemplazar(String tipoContenido, byte[] contenido) {
        if (!TIPOS_PERMITIDOS.contains(tipoContenido)) {
            throw new IllegalArgumentException("La imagen del QR tiene que ser PNG, JPEG o WebP.");
        }
        if (contenido == null || contenido.length == 0) {
            throw new IllegalArgumentException("La imagen del QR está vacía.");
        }
        if (contenido.length > TAMANO_MAXIMO) {
            throw new IllegalArgumentException("La imagen del QR no puede pesar más de 1 MB.");
        }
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
