package com.sant1sz.parche.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sant1sz.parche.IntegracionTest;
import com.sant1sz.parche.config.UsuariosDemo;
import com.sant1sz.parche.model.Rol;
import com.sant1sz.parche.model.Usuario;
import com.sant1sz.parche.service.CookiesComensal;
import com.sant1sz.parche.service.LlamadoService;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("Llamar al mesero")
class LlamadoTest extends IntegracionTest {

    private static final String MESA_1 = "hGo0Aj_ObuejR_d4UPJumA";

    /** Las lecturas con JDBC no ven lo que JPA aún no envió a la base (la prueba es una sola transacción). */
    @Autowired
    private EntityManager em;

    private Cookie mesero;

    @BeforeEach
    void preparar() throws Exception {
        mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
    }

    @Nested
    @DisplayName("el comensal")
    class ElComensal {

        @Test
        @DisplayName("llama con motivo; el mesero lo ve con la mesa, quién llama y el motivo; tocar otra vez no crea otro, pero cambia el motivo")
        void llamarConMotivo() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana);
            llamar(ana, "PREGUNTA").andExpect(status().isOk())
                    .andExpect(jsonPath("$.miLlamado.estado").value("PENDIENTE"))
                    .andExpect(jsonPath("$.miLlamado.motivo").value("PREGUNTA"))
                    .andExpect(jsonPath("$.miLlamado.segundosParaRecordar").value(180));
            llamar(ana, "OTRO").andExpect(status().isOk()).andExpect(jsonPath("$.miLlamado.motivo").value("OTRO"));
            // Sin motivo no borra el que eligió.
            llamar(ana, null).andExpect(status().isOk()).andExpect(jsonPath("$.miLlamado.motivo").value("OTRO"));
            assertThat(jdbc.queryForObject("select count(*) from llamado where id_comensal = ?", Long.class, ana.id())).isEqualTo(1);

            mesas().andExpect(jsonPath("$[0].numeroMesa").value(1))
                    .andExpect(jsonPath("$[0].llamados", hasSize(1)))
                    .andExpect(jsonPath("$[0].llamados[0].comensal").value("Ana"))
                    .andExpect(jsonPath("$[0].llamados[0].motivo").value("OTRO"))
                    .andExpect(jsonPath("$[0].llamados[0].estado").value("PENDIENTE"))
                    .andExpect(jsonPath("$[0].llamados[0].sinConfirmar").value(false))
                    .andExpect(jsonPath("$[0].llamados[0].enCaminoPor").doesNotExist());
        }

        @Test
        @DisplayName("sin motivo y sin cuerpo también se puede llamar")
        void sinMotivo() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana);
            mockMvc.perform(post("/api/comensal/llamados").with(con(ana.cookie())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.miLlamado.estado").value("PENDIENTE"))
                    .andExpect(jsonPath("$.miLlamado.motivo").doesNotExist());
        }

        @Test
        @DisplayName("un motivo que no existe es un error de validación")
        void motivoInvalido() throws Exception {
            Comensal ana = entrar("Ana");
            llamar(ana, "PROPINA").andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("'Ya no lo necesito' cancela; la mesa dice cuántos segundos faltan para volver a llamar, y a los 30 s se puede")
        void cancelarYEsperar() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana);
            llamar(ana, null);
            mockMvc.perform(post("/api/comensal/llamados/cancelar").with(con(ana.cookie())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.miLlamado").doesNotExist())
                    .andExpect(jsonPath("$.segundosParaLlamar").value(30));
            mesas().andExpect(jsonPath("$[0].llamados", hasSize(0)));

            llamar(ana, null).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("LLAMADO_RECIENTE"));
            reloj.avanzar(Duration.ofMillis(5_400));
            mesa(ana).andExpect(jsonPath("$.segundosParaLlamar").value(25));
            reloj.avanzar(LlamadoService.ESPERA_ENTRE_LLAMADOS.minusMillis(5_400));
            mesa(ana).andExpect(jsonPath("$.segundosParaLlamar").value(0));
            llamar(ana, null).andExpect(status().isOk()).andExpect(jsonPath("$.miLlamado.estado").value("PENDIENTE"));
            // Cancelar sin llamado activo no hace nada.
            mockMvc.perform(post("/api/comensal/llamados/cancelar").with(con(ana.cookie()))).andExpect(status().isOk());
        }

        @Test
        @DisplayName("después de 'Atendido' se puede llamar enseguida, sin espera")
        void atendidoYLlamarEnseguida() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana);
            llamar(ana, "PREGUNTA");
            atendido(idLlamado(ana), mesero).andExpect(status().isOk());
            mesa(ana).andExpect(jsonPath("$.miLlamado.estado").value("ATENDIDO")).andExpect(jsonPath("$.segundosParaLlamar").value(0));
            llamar(ana, "CUBIERTOS").andExpect(status().isOk())
                    .andExpect(jsonPath("$.miLlamado.estado").value("PENDIENTE"))
                    .andExpect(jsonPath("$.miLlamado.motivo").value("CUBIERTOS"));
            mesas().andExpect(jsonPath("$[0].llamados[0].motivo").value("CUBIERTOS"));
        }

        @Test
        @DisplayName("'Recordar al mesero' solo cada 3 minutos y mientras nadie haya dicho 'Voy'")
        void recordarAlMesero() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana);
            recordar(ana).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("SIN_LLAMADO"));
            llamar(ana, null);
            recordar(ana).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("RECORDAR_PRONTO"));
            // En segundos que faltan, no como una hora: no depende del reloj del celular.
            reloj.avanzar(Duration.ofSeconds(60).plusMillis(400));
            mesa(ana).andExpect(jsonPath("$.miLlamado.segundosParaRecordar").value(120));

            reloj.avanzar(LlamadoService.RECORDAR_CADA);
            mesa(ana).andExpect(jsonPath("$.miLlamado.segundosParaRecordar").value(0));
            recordar(ana).andExpect(status().isOk());
            mesa(ana).andExpect(jsonPath("$.miLlamado.segundosParaRecordar").value(180));
            mesas().andExpect(jsonPath("$[0].llamados[0].recordadoEn").exists());
            recordar(ana).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("RECORDAR_PRONTO"));

            reloj.avanzar(LlamadoService.RECORDAR_CADA);
            voy(idLlamado(ana), mesero).andExpect(status().isOk());
            recordar(ana).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("LLAMADO_EN_CAMINO"));
        }
    }

    @Nested
    @DisplayName("quien no está confirmado")
    class SinConfirmar {

        @Test
        @DisplayName("puede llamar; el mesero lo ve marcado y el llamado no mantiene viva la mesa")
        void puedeLlamar() throws Exception {
            Comensal foto = entrar("Foto");
            var antes = jdbc.queryForObject("select ultima_actividad_en from sesion_mesa where id = ?", java.sql.Timestamp.class, foto.sesion());
            reloj.avanzar(Duration.ofMinutes(1));
            llamar(foto, "OTRO").andExpect(status().isOk());
            mesas().andExpect(jsonPath("$[0].llamados[0].sinConfirmar").value(true));
            assertThat(jdbc.queryForObject("select ultima_actividad_en from sesion_mesa where id = ?", java.sql.Timestamp.class, foto.sesion()))
                    .isEqualTo(antes);
        }

        @Test
        @DisplayName("como mucho 2 activos y 3 cada 10 minutos por mesa")
        void limites() throws Exception {
            Comensal a = entrar("A");
            Comensal b = entrar("B");
            Comensal c = entrar("C");
            llamar(a, null).andExpect(status().isOk());
            llamar(b, null).andExpect(status().isOk());
            llamar(c, null).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("LLAMADOS_POR_CONFIRMAR"));

            // El mesero atiende uno: queda lugar para un activo más (el tercero de la ventana).
            atendido(idLlamado(a), mesero).andExpect(status().isOk());
            llamar(c, null).andExpect(status().isOk());
            atendido(idLlamado(b), mesero).andExpect(status().isOk());
            Comensal d = entrar("D");
            llamar(d, null).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("LLAMADOS_POR_CONFIRMAR"));

            // Pasada la ventana, se puede otra vez.
            reloj.avanzar(LlamadoService.VENTANA_SIN_CONFIRMAR);
            llamar(d, null).andExpect(status().isOk());

            // Alguien confirmado no tiene esos límites.
            Comensal ana = entrar("Ana");
            confirmar(ana);
            llamar(ana, null).andExpect(status().isOk());
        }

        @Test
        @DisplayName("al confirmar a alguien, sus llamados dejan de contar en esos límites")
        void confirmadosNoCuentan() throws Exception {
            Comensal a = entrar("A");
            Comensal b = entrar("B");
            llamar(a, null).andExpect(status().isOk());
            llamar(b, null).andExpect(status().isOk());
            confirmarTodos(a, b);

            // A y B siguen esperando, pero ya están confirmados: C puede llamar.
            Comensal c = entrar("C");
            llamar(c, null).andExpect(status().isOk());
            mesas().andExpect(jsonPath("$[0].llamados", hasSize(3)));
        }
    }

    @Nested
    @DisplayName("el mesero")
    class ElMesero {

        @Test
        @DisplayName("'Voy': la mesa lo ve y los demás saben quién va; 'Atendido': el comensal lo ve un rato")
        void voyYAtendido() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana);
            llamar(ana, "CUBIERTOS");
            long llamado = idLlamado(ana);

            voy(llamado, mesero).andExpect(status().isOk())
                    .andExpect(jsonPath("$.llamados[0].estado").value("EN_CAMINO"))
                    .andExpect(jsonPath("$.llamados[0].enCaminoPor").value("Andrés Gómez"));
            mesa(ana).andExpect(jsonPath("$.miLlamado.estado").value("EN_CAMINO"))
                    .andExpect(jsonPath("$.miLlamado.segundosParaRecordar").doesNotExist());

            // Otro mesero no "va" encima del primero; el mismo puede repetir.
            Cookie dueno = sesionDemo(UsuariosDemo.CORREO_DUENO);
            voy(llamado, dueno).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.codigo").value("LLAMADO_EN_CAMINO"))
                    .andExpect(jsonPath("$.detail").value("Ya va Andrés Gómez a esa mesa."));
            voy(llamado, mesero).andExpect(status().isOk());

            atendido(llamado, dueno).andExpect(status().isOk()).andExpect(jsonPath("$.llamados", hasSize(0)));
            atendido(llamado, mesero).andExpect(status().isOk());
            mesa(ana).andExpect(jsonPath("$.miLlamado.estado").value("ATENDIDO"));
            reloj.avanzar(LlamadoService.ATENDIDO_VISIBLE);
            mesa(ana).andExpect(jsonPath("$.miLlamado").doesNotExist());
            voy(llamado, mesero).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("LLAMADO_TERMINADO"));
        }

        @Test
        @DisplayName("se ordenan del más antiguo al más nuevo")
        void orden() throws Exception {
            Comensal ana = entrar("Ana");
            Comensal beto = entrar("Beto");
            confirmarTodos(ana, beto);
            llamar(beto, null);
            reloj.avanzar(Duration.ofSeconds(5));
            llamar(ana, null);
            mesas().andExpect(jsonPath("$[0].llamados[0].comensal").value("Beto"))
                    .andExpect(jsonPath("$[0].llamados[1].comensal").value("Ana"));
        }

        @Test
        @DisplayName("la cocina no atiende llamados, y otro negocio no los ve ni los toca")
        void permisosYAislamiento() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana);
            llamar(ana, null);
            long llamado = idLlamado(ana);

            Cookie cocina = sesionDemo(UsuariosDemo.CORREO_COCINA);
            voy(llamado, cocina).andExpect(status().isForbidden());
            atendido(llamado, cocina).andExpect(status().isForbidden());

            Usuario ajeno = crearUsuario(Rol.MESERO, CONTRASENA_DEMO);
            Cookie meseroAjeno = ingresar(ajeno.getCorreo(), CONTRASENA_DEMO);
            voy(llamado, meseroAjeno).andExpect(status().isNotFound());
            atendido(llamado, meseroAjeno).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/personal/mesas").with(con(meseroAjeno))).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
            mesas().andExpect(jsonPath("$[0].llamados[0].estado").value("PENDIENTE"));
        }
    }

    @Nested
    @DisplayName("al quitar a la persona o cerrar la mesa")
    class AlTerminar {

        @Test
        @DisplayName("quitar a alguien descarta su llamado")
        void quitar() throws Exception {
            Comensal ana = entrar("Ana");
            Comensal beto = entrar("Beto");
            confirmar(ana);
            llamar(beto, null);
            llamar(ana, null);
            mockMvc.perform(post("/api/personal/sesiones/{id}/comensales/{c}/retirar", beto.sesion(), beto.id()).with(con(mesero))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"totalPedido\": 0, \"totalCarrito\": 0, \"confirmado\": false}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.llamados", hasSize(1)))
                    .andExpect(jsonPath("$.llamados[0].comensal").value("Ana"));
            assertThat(estado(beto)).isEqualTo("DESCARTADO");
        }

        @Test
        @DisplayName("cerrar la mesa descarta sus llamados y no lo impide un llamado activo")
        void cerrarLaMesa() throws Exception {
            Comensal ana = entrar("Ana");
            confirmar(ana);
            llamar(ana, null);
            voy(idLlamado(ana), mesero);
            mockMvc.perform(post("/api/personal/sesiones/{id}/cerrar", ana.sesion()).with(con(mesero))).andExpect(status().isNoContent());
            assertThat(estado(ana)).isEqualTo("DESCARTADO");
        }

        @Test
        @DisplayName("una mesa abandonada descarta sus llamados al abrirse otra sesión")
        void abandonada() throws Exception {
            Comensal foto = entrar("Foto");
            llamar(foto, null);
            reloj.avanzar(Duration.ofHours(1));
            entrar("Ana");
            assertThat(estado(foto)).isEqualTo("DESCARTADO");
        }
    }

    @Test
    @DisplayName("la base admite un solo llamado activo por persona (V6)")
    void unoActivoPorPersona() throws Exception {
        Comensal ana = entrar("Ana");
        llamar(ana, null);
        falla(() -> jdbc.update("""
                insert into llamado (id_negocio, id_sesion, id_comensal, estado, sin_confirmar, creado_en)
                values (?, ?, ?, 'PENDIENTE', true, now())
                """, idCafeLaCeiba(), ana.sesion(), ana.id()));
        falla(() -> jdbc.update("""
                insert into llamado (id_negocio, id_sesion, id_comensal, estado, sin_confirmar, creado_en, terminado_en)
                values (?, ?, ?, 'ATENDIDO', true, now(), now())
                """, idCafeLaCeiba(), ana.sesion(), ana.id()));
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
        StringBuilder ids = new StringBuilder();
        for (Comensal c : comensales) {
            ids.append(ids.isEmpty() ? "" : ", ").append(c.id());
        }
        mockMvc.perform(post("/api/personal/sesiones/{id}/confirmar", comensales[0].sesion()).with(con(mesero))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comensales\": [" + ids + "]}"))
                .andExpect(status().isOk());
    }

    private ResultActions llamar(Comensal comensal, String motivo) throws Exception {
        return mockMvc.perform(post("/api/comensal/llamados").with(con(comensal.cookie()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(motivo == null ? "{}" : "{\"motivo\": \"" + motivo + "\"}"));
    }

    private ResultActions recordar(Comensal comensal) throws Exception {
        return mockMvc.perform(post("/api/comensal/llamados/recordar").with(con(comensal.cookie())));
    }

    private ResultActions mesa(Comensal comensal) throws Exception {
        return mockMvc.perform(get("/api/comensal/mesa").with(con(comensal.cookie()))).andExpect(status().isOk());
    }

    private ResultActions mesas() throws Exception {
        return mockMvc.perform(get("/api/personal/mesas").with(con(mesero))).andExpect(status().isOk());
    }

    private ResultActions voy(long llamado, Cookie quien) throws Exception {
        return mockMvc.perform(post("/api/personal/llamados/{id}/voy", llamado).with(con(quien)));
    }

    private ResultActions atendido(long llamado, Cookie quien) throws Exception {
        return mockMvc.perform(post("/api/personal/llamados/{id}/atendido", llamado).with(con(quien)));
    }

    private long idLlamado(Comensal comensal) {
        return jdbc.queryForObject("select max(id) from llamado where id_comensal = ?", Long.class, comensal.id());
    }

    private String estado(Comensal comensal) {
        em.flush();
        return jdbc.queryForObject("select estado from llamado where id_comensal = ? order by id desc limit 1", String.class, comensal.id());
    }

    private static long numero(MvcResult r, String ruta) throws Exception {
        return ((Number) JsonPath.read(r.getResponse().getContentAsString(), ruta)).longValue();
    }
}
