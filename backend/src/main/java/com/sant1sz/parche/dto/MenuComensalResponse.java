package com.sant1sz.parche.dto;

import java.util.List;

/**
 * El menú tal como lo ve un comensal en la mesa: las categorías activas, en orden, con todos sus
 * productos. Los agotados vienen con {@code disponible = false} (se muestran sin botón).
 */
public record MenuComensalResponse(List<Categoria> categorias) {

    public record Categoria(Long id, String nombre, List<Producto> productos) {
    }

    /** {@code precio} en pesos colombianos, sin decimales. */
    public record Producto(Long id, String nombre, String descripcion, long precio, boolean disponible) {
    }
}
