package com.sant1sz.parche;

import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Crea filas para las pruebas con SQL directo, para probar las restricciones de la base sin
 * depender de los servicios. Cada método devuelve el id creado.
 */
public final class DatosDePrueba {

    private final JdbcTemplate jdbc;

    DatosDePrueba(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long negocio() {
        String slug = "prueba-" + UUID.randomUUID().toString().substring(0, 8);
        return id("insert into negocio (nombre, slug) values ('Negocio de prueba', ?) returning id", slug);
    }

    public long mesa(long idNegocio, int numero) {
        String token = UUID.randomUUID().toString().replace("-", "");
        return id("insert into mesa (id_negocio, numero, token) values (?, ?, ?) returning id", idNegocio, numero, token);
    }

    public long usuario(long idNegocio) {
        String correo = UUID.randomUUID() + "@prueba.local";
        return id("""
                insert into usuario (id_negocio, nombre, correo, hash_contrasena, rol)
                values (?, 'Mesero de prueba', ?, 'no-es-un-hash-real', 'MESERO') returning id
                """, idNegocio, correo);
    }

    public long producto(long idNegocio, long precio) {
        long categoria = id("insert into categoria (id_negocio, nombre) values (?, ?) returning id",
                idNegocio, "Categoría " + UUID.randomUUID());
        return id("""
                insert into producto (id_negocio, id_categoria, nombre, precio)
                values (?, ?, ?, ?) returning id
                """, idNegocio, categoria, "Producto " + UUID.randomUUID(), precio);
    }

    public long sesion(long idNegocio, long idMesa) {
        return id("insert into sesion_mesa (id_negocio, id_mesa) values (?, ?) returning id", idNegocio, idMesa);
    }

    public long comensal(long idNegocio, long idSesion, String nombre, int orden) {
        return id("""
                insert into comensal (id_negocio, id_sesion, nombre, orden, token_hash)
                values (?, ?, ?, ?, ?) returning id
                """, idNegocio, idSesion, nombre, orden, hashAleatorio());
    }

    public long pedido(long idNegocio, long idSesion, long idComensal) {
        return id("insert into pedido (id_negocio, id_sesion, id_comensal) values (?, ?, ?) returning id",
                idNegocio, idSesion, idComensal);
    }

    /** Ítem en el carrito si {@code idPedido} es null. */
    public long item(long idNegocio, long idSesion, long idComensal, long idProducto, Long idPedido, long precio, int cantidad) {
        return id("""
                insert into item_pedido (id_negocio, id_sesion, id_comensal, id_producto, id_pedido,
                                         nombre_producto, precio_unitario, cantidad)
                values (?, ?, ?, ?, ?, 'Producto', ?, ?) returning id
                """, idNegocio, idSesion, idComensal, idProducto, idPedido, precio, cantidad);
    }

    /** Pago confirmado en efectivo por un mesero del negocio. */
    public long pago(long idNegocio, long idSesion, long idPagador, long monto, long idMesero) {
        return id("""
                insert into pago (id_negocio, id_sesion, id_comensal_pagador, monto, metodo, estado,
                                  confirmado_en, confirmado_por)
                values (?, ?, ?, ?, 'EFECTIVO', 'CONFIRMADO', now(), ?) returning id
                """, idNegocio, idSesion, idPagador, monto, idMesero);
    }

    public void cubrir(long idNegocio, long idSesion, long idPago, long idComensal) {
        jdbc.update("insert into pago_comensal (id_negocio, id_sesion, id_pago, id_comensal) values (?, ?, ?, ?)",
                idNegocio, idSesion, idPago, idComensal);
    }

    public static String hashAleatorio() {
        byte[] bytes = new byte[32];
        ThreadLocalRandom.current().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private long id(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
