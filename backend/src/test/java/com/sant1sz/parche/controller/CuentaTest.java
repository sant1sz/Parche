package com.sant1sz.parche.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sant1sz.parche.IntegracionTest;
import com.sant1sz.parche.config.UsuariosDemo;
import com.sant1sz.parche.model.Rol;
import com.sant1sz.parche.model.Usuario;
import com.sant1sz.parche.service.CookiesComensal;
import jakarta.servlet.http.Cookie;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("Cuenta dividida y pagos")
class CuentaTest extends IntegracionTest {

    private static final String MESA_1 = "hGo0Aj_ObuejR_d4UPJumA";
    /** Precios de la demo (db/demo/R__demo_cafe_la_ceiba.sql). */
    private static final long CALENTADO = 18_000;
    private static final long TINTO = 3_500;

    private Cookie mesero;
    private long calentado;
    private long tinto;

    @BeforeEach
    void preparar() throws Exception {
        mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
        calentado = producto("Calentado paisa");
        tinto = producto("Tinto");
    }

    @Nested
    @DisplayName("la cuenta")
    class LaCuenta {

        @Test
        @DisplayName("cada parte es lo que la cocina vio y no se canceló; quien el mesero quitó también paga")
        void partes() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana);
            pedir(ana, calentado, 1);
            pedir(ana, tinto, 2);
            Comensal beto = entrar("Beto");
            confirmar(beto);
            long cancelado = pedir(beto, tinto, 1);
            mockMvc.perform(post("/api/personal/pedidos/{id}/cancelar", cancelado).with(con(mesero))).andExpect(status().isOk());
            Comensal caro = entrar("Caro");
            pedir(caro, calentado, 1); // retenido: Caro sin confirmar, la cocina no lo vio
            Comensal dani = entrar("Dani");
            confirmar(dani);
            pedir(dani, tinto, 1);
            retirar(dani);

            cuenta(ana)
                    .andExpect(jsonPath("$.estado").value("ABIERTA"))
                    .andExpect(jsonPath("$.demo").value(true))
                    .andExpect(jsonPath("$.partes[*].nombre").value(contains("Ana", "Beto", "Caro", "Dani")))
                    .andExpect(jsonPath("$.partes[0].yo").value(true))
                    .andExpect(jsonPath("$.partes[0].consumo").value(CALENTADO + 2 * TINTO))
                    .andExpect(jsonPath("$.partes[0].lineas[1].subtotal").value(2 * TINTO))
                    .andExpect(jsonPath("$.partes[1].consumo").value(0))
                    .andExpect(jsonPath("$.partes[2].consumo").value(0))
                    .andExpect(jsonPath("$.partes[3].retirado").value(true))
                    .andExpect(jsonPath("$.partes[3].consumo").value(TINTO))
                    .andExpect(jsonPath("$.totalMesa").value(CALENTADO + 3 * TINTO))
                    .andExpect(jsonPath("$.pendiente").value(CALENTADO + 3 * TINTO))
                    .andExpect(jsonPath("$.breb").doesNotExist());
        }

        @Test
        @DisplayName("pedir la cuenta: nadie pide más hasta que el mesero la reabre")
        void pedirYReabrir() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana);
            pedir(ana, tinto, 1);
            mockMvc.perform(post("/api/comensal/cuenta/pedir").with(con(ana.cookie())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("CUENTA_PEDIDA"));
            agregar(ana, tinto, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CUENTA_PEDIDA"));

            mockMvc.perform(post("/api/personal/sesiones/{id}/reabrir", ana.sesion()).with(con(mesero)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("ABIERTA"));
            agregar(ana, tinto, 1).andExpect(status().isOk());
            mockMvc.perform(post("/api/personal/sesiones/{id}/reabrir", ana.sesion()).with(con(mesero)))
                    .andExpect(status().isConflict());
        }
    }

    @Nested
    @DisplayName("pagar")
    class Pagar {

        @Test
        @DisplayName("pagar la propia con propina; otra persona paga la suya y la de quien se fue; la mesa ve quién pagó")
        void porUnoYPorOtros() throws Exception {
            Comensal ana = entrar("Ana");
            Comensal beto = entrar("Beto");
            Comensal caro = entrar("Caro");
            confirmarTodos(ana, beto, caro);
            pedir(ana, calentado, 1);
            pedir(beto, tinto, 2);
            pedir(caro, tinto, 1);
            retirar(caro);

            pagar(ana, CALENTADO, 1_800, "BREB", ana.id()).andExpect(status().isOk())
                    .andExpect(jsonPath("$.partes[0].cobertura.estado").value("AVISADO"))
                    .andExpect(jsonPath("$.partes[0].cobertura.metodo").value("BREB"))
                    .andExpect(jsonPath("$.porConfirmar").value(CALENTADO));
            pagar(beto, 3 * TINTO, 0, "EFECTIVO", beto.id(), caro.id()).andExpect(status().isOk())
                    .andExpect(jsonPath("$.partes[2].nombre").value("Caro"))
                    .andExpect(jsonPath("$.partes[2].cobertura.pagador").value("Beto"))
                    .andExpect(jsonPath("$.pendiente").value(0));
            assertThat(jdbc.queryForObject("select propina from pago where id_comensal_pagador = ?", Long.class, ana.id()))
                    .isEqualTo(1_800);
        }

        @Test
        @DisplayName("quien sigue en la mesa ve que otra persona pagó su parte")
        void otroPagoMiParte() throws Exception {
            Comensal ana = entrar("Ana");
            Comensal beto = entrar("Beto");
            confirmarTodos(ana, beto);
            pedir(ana, tinto, 1);
            pagar(beto, TINTO, 0, "BREB", ana.id()).andExpect(status().isOk());
            cuenta(ana)
                    .andExpect(jsonPath("$.partes[0].yo").value(true))
                    .andExpect(jsonPath("$.partes[0].cobertura.pagador").value("Beto"))
                    .andExpect(jsonPath("$.partes[0].cobertura.idPagador").value(beto.id()));
        }

        @Test
        @DisplayName("la misma parte no se paga dos veces, y una cuenta que cambió no se paga a ciegas")
        void sinDoblesNiMontoViejo() throws Exception {
            Comensal ana = entrar("Ana");
            Comensal beto = entrar("Beto");
            confirmarTodos(ana, beto);
            pedir(ana, tinto, 1);
            pagar(ana, TINTO, 0, "BREB", ana.id()).andExpect(status().isOk());
            pagar(beto, TINTO, 0, "BREB", ana.id())
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PARTE_YA_PAGADA"));

            pedir(beto, calentado, 1);
            pagar(beto, 15_000, 0, "BREB", beto.id())
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CUENTA_DESACTUALIZADA"));
            // La misma persona dos veces: el error dice eso, aunque el monto visto la cuente dos veces.
            pagar(beto, 2 * CALENTADO, 0, "BREB", beto.id(), beto.id())
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errores[0].campo").value("comensales"));
        }

        @Test
        @DisplayName("quien el mesero no ha confirmado no pide la cuenta ni avisa pagos")
        void sinConfirmar() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana);
            pedir(ana, tinto, 1);
            Comensal foto = entrar("Foto");
            pagar(foto, TINTO, 0, "BREB", ana.id())
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SIN_CONFIRMAR"));
            mockMvc.perform(post("/api/comensal/cuenta/pedir").with(con(foto.cookie())))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SIN_CONFIRMAR"));
            cuenta(ana).andExpect(jsonPath("$.estado").value("ABIERTA")).andExpect(jsonPath("$.partes[0].cobertura").doesNotExist());
        }

        @Test
        @DisplayName("la propina es voluntaria, en pesos enteros y con tope; una parte en cero no se paga")
        void limites() throws Exception {
            Comensal ana = entrar("Ana");
            Comensal beto = entrar("Beto");
            confirmarTodos(ana, beto);
            pedir(ana, calentado, 1);
            // Tope: el 30 % de $18.000 es $5.400; manda el mínimo de $10.000.
            pagar(ana, CALENTADO, 10_001, "BREB", ana.id())
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores[0].campo").value("propina"));
            pagar(ana, CALENTADO, -1, "BREB", ana.id()).andExpect(status().isBadRequest());
            pagar(ana, 0, 0, "BREB", beto.id())
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores[0].campo").value("comensales"));
            pagar(ana, CALENTADO, 10_000, "BREB", ana.id()).andExpect(status().isOk());
        }

        @Test
        @DisplayName("quien ya está cubierto no pide más, y un pedido pagado no se cancela")
        void cubiertoNoPide() throws Exception {
            Comensal ana = entrar("Ana");
            Comensal beto = entrar("Beto");
            confirmarTodos(ana, beto);
            long pedido = pedir(ana, calentado, 1);
            pagar(ana, CALENTADO, 0, "EFECTIVO", ana.id()).andExpect(status().isOk());

            agregar(ana, tinto, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PARTE_PAGADA"));
            agregar(beto, tinto, 1).andExpect(status().isOk());
            mockMvc.perform(post("/api/personal/pedidos/{id}/cancelar", pedido).with(con(mesero)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PEDIDO_PAGADO"));
        }
    }

    @Nested
    @DisplayName("el mesero")
    class ElMesero {

        @Test
        @DisplayName("confirma un pago avisado y la mesa queda pagada")
        void confirmarPago() throws Exception {
            Comensal ana = entrar("Ana");
            confirmarTodos(ana);
            pedir(ana, calentado, 1);
            miParte(ana, "SIN_PAGAR");
            pagar(ana, CALENTADO, 0, "BREB", ana.id());
            miParte(ana, "POR_CONFIRMAR");
            long pago = jdbc.queryForObject("select id from pago where id_sesion = ?", Long.class, ana.sesion());

            mesaDelMesero()
                    .andExpect(jsonPath("$[0].cuenta.partes[0].estado").value("POR_CONFIRMAR"))
                    .andExpect(jsonPath("$[0].cuenta.pagos[0].metodo").value("BREB"))
                    .andExpect(jsonPath("$[0].cuenta.pagos[0].cubre").value(contains("Ana")))
                    .andExpect(jsonPath("$[0].cuenta.pagada").value(false));
            mockMvc.perform(post("/api/personal/pagos/{id}/confirmar", pago).with(con(mesero)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cuenta.partes[0].estado").value("PAGADO"))
                    .andExpect(jsonPath("$.cuenta.pagada").value(true));
            miParte(ana, "PAGADO");
            mockMvc.perform(post("/api/personal/pagos/{id}/confirmar", pago).with(con(mesero))).andExpect(status().isOk());
            cuenta(ana).andExpect(jsonPath("$.partes[0].cobertura.estado").value("CONFIRMADO"));
        }

        @Test
        @DisplayName("\"No llegó\": el pago pasa al historial y las partes vuelven a \"Sin pagar\"")
        void noLlego() throws Exception {
            Comensal ana = entrar("Ana");
            Comensal beto = entrar("Beto");
            confirmarTodos(ana, beto);
            pedir(ana, calentado, 1);
            pedir(beto, tinto, 1);
            pagar(ana, CALENTADO + TINTO, 1_000, "BREB", ana.id(), beto.id());
            long pago = jdbc.queryForObject("select id from pago where id_sesion = ?", Long.class, ana.sesion());

            mockMvc.perform(post("/api/personal/pagos/{id}/rechazar", pago).with(con(mesero)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cuenta.partes[*].estado").value(contains("SIN_PAGAR", "SIN_PAGAR")))
                    .andExpect(jsonPath("$.cuenta.pagos").isEmpty())
                    .andExpect(jsonPath("$.cuenta.rechazados[0].pagador").value("Ana"))
                    .andExpect(jsonPath("$.cuenta.rechazados[0].cubria").value(contains("Ana", "Beto")))
                    .andExpect(jsonPath("$.cuenta.rechazados[0].monto").value(CALENTADO + TINTO))
                    .andExpect(jsonPath("$.cuenta.rechazados[0].metodo").value("BREB"));
            var historial = jdbc.queryForMap("select monto, propina, metodo, rechazado_por from pago_rechazado where id_sesion = ?", ana.sesion());
            assertThat(historial.get("propina")).isEqualTo(1_000L);
            assertThat(jdbc.queryForList("select id_comensal from pago_rechazado_comensal", Long.class))
                    .containsExactlyInAnyOrder(ana.id(), beto.id());
            // Ya sin cubrir: Ana vuelve a poder pagar (y a pedir).
            agregar(ana, tinto, 1).andExpect(status().isOk());
            mockMvc.perform(post("/api/personal/pagos/{id}/rechazar", pago).with(con(mesero))).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("un pago confirmado no se rechaza; el mesero registra un cobro en efectivo")
        void registrar() throws Exception {
            Comensal ana = entrar("Ana");
            confirmarTodos(ana);
            pedir(ana, calentado, 1);
            mockMvc.perform(post("/api/personal/sesiones/{id}/pagos", ana.sesion()).with(con(mesero))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpoPago(CALENTADO, 0, "EFECTIVO", ana.id())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cuenta.pagos[0].estado").value("CONFIRMADO"))
                    .andExpect(jsonPath("$.cuenta.pagada").value(true));
            long pago = jdbc.queryForObject("select id from pago where id_sesion = ?", Long.class, ana.sesion());
            mockMvc.perform(post("/api/personal/pagos/{id}/rechazar", pago).with(con(mesero)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("PAGO_YA_CONFIRMADO"));
        }

        @Test
        @DisplayName("cerrar con pendientes responde la lista; sin pendientes (o forzando) se cierra")
        void cerrarConPendientes() throws Exception {
            Comensal ana = entrar("Ana");
            Comensal beto = entrar("Beto");
            confirmarTodos(ana, beto);
            long pedidoAna = pedir(ana, calentado, 1);
            long pedidoBeto = pedir(beto, tinto, 1);
            pagar(ana, CALENTADO, 0, "BREB", ana.id());

            cerrar(ana.sesion(), null)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("CIERRE_CON_PENDIENTES"))
                    .andExpect(jsonPath("$.sinPagar[0].nombre").value("Beto"))
                    .andExpect(jsonPath("$.sinPagar[0].monto").value(TINTO))
                    .andExpect(jsonPath("$.pagosPorConfirmar").value(1))
                    .andExpect(jsonPath("$.pedidosSinEntregar").value(2));

            // Todo en orden: pagado, confirmado y entregado.
            pagar(beto, TINTO, 0, "EFECTIVO", beto.id());
            for (Long pago : jdbc.queryForList("select id from pago where id_sesion = ?", Long.class, ana.sesion())) {
                mockMvc.perform(post("/api/personal/pagos/{id}/confirmar", pago).with(con(mesero))).andExpect(status().isOk());
            }
            Cookie cocina = sesionDemo(UsuariosDemo.CORREO_COCINA);
            for (long pedido : new long[] {pedidoAna, pedidoBeto}) {
                mockMvc.perform(post("/api/cocina/pedidos/{id}/listo", pedido).with(con(cocina))).andExpect(status().isOk());
                mockMvc.perform(post("/api/personal/pedidos/{id}/entregado", pedido).with(con(mesero))).andExpect(status().isOk());
            }
            cerrar(ana.sesion(), null).andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("forzar cierra aunque haya pendientes; nada de esto toca otro negocio")
        void forzarYAislamiento() throws Exception {
            Comensal ana = entrar("Ana");
            confirmarTodos(ana);
            pedir(ana, calentado, 1);
            pagar(ana, CALENTADO, 0, "BREB", ana.id());
            long pago = jdbc.queryForObject("select id from pago where id_sesion = ?", Long.class, ana.sesion());

            Usuario ajeno = crearUsuario(Rol.MESERO, CONTRASENA_DEMO);
            Cookie meseroAjeno = ingresar(ajeno.getCorreo(), CONTRASENA_DEMO);
            mockMvc.perform(post("/api/personal/pagos/{id}/confirmar", pago).with(con(meseroAjeno))).andExpect(status().isNotFound());
            mockMvc.perform(post("/api/personal/pagos/{id}/rechazar", pago).with(con(meseroAjeno))).andExpect(status().isNotFound());
            mockMvc.perform(post("/api/personal/sesiones/{id}/reabrir", ana.sesion()).with(con(meseroAjeno))).andExpect(status().isNotFound());

            cerrar(ana.sesion(), true).andExpect(status().isNoContent());
        }
    }

    @Nested
    @DisplayName("Bre-B del negocio")
    class BreB {

        /** Un PNG de 1 × 1 píxel. */
        private static final byte[] PNG = {
                (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D, 'I', 'H', 'D', 'R', 0, 0, 0, 1, 0, 0, 0, 1, 8, 6,
                0, 0, 0, 0x1F, 0x15, (byte) 0xC4, (byte) 0x89};

        @Test
        @DisplayName("el dueño guarda la llave y el QR; el comensal los ve, y el QR es el de su negocio")
        void llaveYQr() throws Exception {
            Cookie dueno = sesionDemo(UsuariosDemo.CORREO_DUENO);
            mockMvc.perform(put("/api/negocio/pagos").with(con(dueno)).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"llave\": \" @cafelaceiba \", \"titular\": \"Café La Ceiba S.A.S.\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.llave").value("@cafelaceiba"))
                    .andExpect(jsonPath("$.demo").value(true));
            subirQr(dueno, PNG, "qr.png", "image/png").andExpect(status().isOk()).andExpect(jsonPath("$.tieneQr").value(true));

            Comensal ana = entrar("Ana");
            cuenta(ana).andExpect(jsonPath("$.breb.llave").value("@cafelaceiba"))
                    .andExpect(jsonPath("$.breb.titular").value("Café La Ceiba S.A.S."))
                    .andExpect(jsonPath("$.breb.tieneQr").value(true));
            mockMvc.perform(get("/api/comensal/cuenta/qr").with(con(ana.cookie())))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", "image/png"))
                    .andExpect(content().bytes(PNG));

            mockMvc.perform(delete("/api/negocio/pagos/qr").with(con(dueno))).andExpect(jsonPath("$.tieneQr").value(false));
            mockMvc.perform(get("/api/comensal/cuenta/qr").with(con(ana.cookie()))).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("el tipo sale de los bytes, no del nombre; más de 1 MB no; solo el dueño")
        void validacion() throws Exception {
            Cookie dueno = sesionDemo(UsuariosDemo.CORREO_DUENO);
            subirQr(dueno, "no soy una imagen".getBytes(), "qr.png", "image/png")
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores[0].campo").value("archivo"));
            byte[] grande = Arrays.copyOf(PNG, 1024 * 1024 + 1);
            subirQr(dueno, grande, "qr.png", "image/png").andExpect(status().isBadRequest());
            byte[] webp = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};
            subirQr(dueno, webp, "qr.bin", "application/octet-stream").andExpect(status().isOk());
            // El tipo guardado es el de los bytes (WebP), aunque el nombre y el tipo declarado digan otra cosa.
            mockMvc.perform(get("/api/negocio/pagos/qr").with(con(dueno)))
                    .andExpect(status().isOk()).andExpect(header().string("Content-Type", "image/webp"));

            mockMvc.perform(get("/api/negocio/pagos").with(con(mesero))).andExpect(status().isForbidden());
            subirQr(mesero, PNG, "qr.png", "image/png").andExpect(status().isForbidden());
            Usuario otroDueno = crearUsuario(Rol.DUENO, CONTRASENA_DEMO);
            Cookie ajeno = ingresar(otroDueno.getCorreo(), CONTRASENA_DEMO);
            mockMvc.perform(get("/api/negocio/pagos").with(con(ajeno))).andExpect(jsonPath("$.tieneQr").value(false));
            mockMvc.perform(get("/api/negocio/pagos/qr").with(con(ajeno))).andExpect(status().isNotFound());
        }

        private ResultActions subirQr(Cookie quien, byte[] bytes, String nombre, String tipo) throws Exception {
            return mockMvc.perform(multipart(HttpMethod.PUT, "/api/negocio/pagos/qr")
                    .file(new MockMultipartFile("archivo", nombre, tipo, bytes)).with(con(quien)));
        }
    }

    @Test
    @DisplayName("la base no admite un rechazo anterior al aviso (V5)")
    void restriccionV5() {
        long negocio = idCafeLaCeiba();
        falla(() -> jdbc.update("""
                insert into pago_rechazado (id_negocio, id_sesion, id_comensal_pagador, monto, metodo, avisado_en, rechazado_en, rechazado_por)
                values (?, 0, 0, 1000, 'BREB', now(), now() - interval '1 minute', 0)
                """, negocio));
    }

    // ---------------------------------------------------------------------------------------------

    private record Comensal(Cookie cookie, long id, long sesion) {
    }

    private Comensal entrar(String nombre) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/mesas/{token}/comensales", MESA_1)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\": \"" + nombre + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return new Comensal(r.getResponse().getCookie(CookiesComensal.NOMBRE), numero(r, "$.yo.id"), numero(r, "$.idSesion"));
    }

    private void confirmar(Comensal comensal) throws Exception {
        confirmarTodos(comensal);
    }

    private void confirmarTodos(Comensal... comensales) throws Exception {
        String ids = String.join(", ", Arrays.stream(comensales).map(c -> String.valueOf(c.id())).toList());
        mockMvc.perform(post("/api/personal/sesiones/{id}/confirmar", comensales[0].sesion()).with(con(mesero))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comensales\": [" + ids + "]}"))
                .andExpect(status().isOk());
    }

    private void retirar(Comensal comensal) throws Exception {
        long carrito = 0;
        long pedido = jdbc.queryForObject("""
                select coalesce(sum(i.precio_unitario * i.cantidad), 0) from item_pedido i join pedido p on p.id = i.id_pedido
                where i.id_comensal = ? and p.estado <> 'CANCELADO'
                """, Long.class, comensal.id());
        boolean confirmado = jdbc.queryForObject("select confirmado_en is not null from comensal where id = ?", Boolean.class, comensal.id());
        mockMvc.perform(post("/api/personal/sesiones/{id}/comensales/{c}/retirar", comensal.sesion(), comensal.id()).with(con(mesero))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"totalPedido\": %d, \"totalCarrito\": %d, \"confirmado\": %b}".formatted(pedido, carrito, confirmado)))
                .andExpect(status().isOk());
    }

    private ResultActions agregar(Comensal comensal, long producto, int cantidad) throws Exception {
        return mockMvc.perform(post("/api/comensal/carrito").with(con(comensal.cookie()))
                .contentType(MediaType.APPLICATION_JSON).content("{\"idProducto\": %d, \"cantidad\": %d}".formatted(producto, cantidad)));
    }

    /** Agrega y pide; devuelve el id del pedido. */
    private long pedir(Comensal comensal, long producto, int cantidad) throws Exception {
        agregar(comensal, producto, cantidad).andExpect(status().isOk());
        mockMvc.perform(post("/api/comensal/pedidos").with(con(comensal.cookie()))).andExpect(status().isOk());
        return jdbc.queryForObject("select max(id) from pedido where id_comensal = ?", Long.class, comensal.id());
    }

    /** El estado de la propia parte en la vista de la mesa del comensal (el pie del menú). */
    private void miParte(Comensal comensal, String estado) throws Exception {
        mockMvc.perform(get("/api/comensal/mesa").with(con(comensal.cookie())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.miParte").value(estado));
    }

    private ResultActions cuenta(Comensal comensal) throws Exception {
        return mockMvc.perform(get("/api/comensal/cuenta").with(con(comensal.cookie()))).andExpect(status().isOk());
    }

    private ResultActions pagar(Comensal quien, long monto, long propina, String metodo, long... partes) throws Exception {
        return mockMvc.perform(post("/api/comensal/pagos").with(con(quien.cookie()))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpoPago(monto, propina, metodo, partes)));
    }

    private static String cuerpoPago(long monto, long propina, String metodo, long... partes) {
        String ids = String.join(", ", Arrays.stream(partes).mapToObj(String::valueOf).toList());
        return "{\"comensales\": [%s], \"montoVisto\": %d, \"propina\": %d, \"metodo\": \"%s\"}".formatted(ids, monto, propina, metodo);
    }

    private ResultActions mesaDelMesero() throws Exception {
        return mockMvc.perform(get("/api/personal/mesas").with(con(mesero))).andExpect(status().isOk());
    }

    private ResultActions cerrar(long sesion, Boolean forzar) throws Exception {
        var peticion = post("/api/personal/sesiones/{id}/cerrar", sesion).with(con(mesero));
        if (forzar != null) {
            peticion.contentType(MediaType.APPLICATION_JSON).content("{\"forzar\": " + forzar + "}");
        }
        return mockMvc.perform(peticion);
    }

    private long producto(String nombre) {
        return jdbc.queryForObject("select id from producto where nombre = ? and id_negocio = ?", Long.class, nombre, idCafeLaCeiba());
    }

    private static long numero(MvcResult r, String ruta) throws Exception {
        return ((Number) JsonPath.read(r.getResponse().getContentAsString(), ruta)).longValue();
    }
}
