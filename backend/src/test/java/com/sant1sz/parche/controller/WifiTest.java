package com.sant1sz.parche.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.jayway.jsonpath.JsonPath;
import com.sant1sz.parche.IntegracionTest;
import com.sant1sz.parche.config.UsuariosDemo;
import com.sant1sz.parche.model.Rol;
import com.sant1sz.parche.model.Usuario;
import com.sant1sz.parche.service.CookiesComensal;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@DisplayName("Wi-Fi para los clientes")
@ExtendWith(OutputCaptureExtension.class)
class WifiTest extends IntegracionTest {

    private static final String MESA_1 = "hGo0Aj_ObuejR_d4UPJumA";
    private static final String RED = "La Ceiba Clientes";
    private static final String CLAVE = "cafe;con:leche\"2026";

    @Autowired
    private EntityManager em;

    private Cookie dueno;
    private Cookie mesero;

    @BeforeEach
    void preparar() throws Exception {
        dueno = sesionDemo(UsuariosDemo.CORREO_DUENO);
        mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
    }

    @Test
    @DisplayName("el dueño lo guarda, lo ve y lo borra; el mesero y la cocina no lo configuran")
    void configurar() throws Exception {
        mockMvc.perform(get("/api/negocio/wifi").with(con(dueno))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.red").doesNotExist())
                .andExpect(jsonPath("$.demo").value(true));

        guardar(dueno, RED, CLAVE).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.red").value(RED))
                .andExpect(jsonPath("$.clave").value(CLAVE));
        em.flush();
        assertThat(jdbc.queryForObject("select wifi_red from negocio where id = ?", String.class, idCafeLaCeiba())).isEqualTo(RED);

        guardar(mesero, "Otra", "otra-clave-1").andExpect(status().isForbidden());
        guardar(sesionDemo(UsuariosDemo.CORREO_COCINA), "Otra", "otra-clave-1").andExpect(status().isForbidden());
        mockMvc.perform(get("/api/negocio/wifi").with(con(mesero))).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/negocio/wifi").with(con(mesero))).andExpect(status().isForbidden());

        // El nombre de la red va tal cual, con sus espacios: si no, el QR apunta a otra red.
        guardar(dueno, "LaCeiba ", CLAVE).andExpect(status().isOk()).andExpect(jsonPath("$.red").value("LaCeiba "));
        guardar(dueno, RED, CLAVE).andExpect(status().isOk());

        // Sin clave: una red abierta.
        guardar(dueno, RED, "").andExpect(status().isOk()).andExpect(jsonPath("$.clave").doesNotExist());

        mockMvc.perform(delete("/api/negocio/wifi").with(con(dueno))).andExpect(status().isOk())
                .andExpect(jsonPath("$.red").doesNotExist());
        mockMvc.perform(get("/api/personal/wifi").with(con(mesero))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Este local no tiene Wi-Fi para clientes."));
    }

    @Test
    @DisplayName("las validaciones nunca repiten la clave, ni en la respuesta ni en los registros")
    void validaciones(CapturedOutput salida) throws Exception {
        guardar(dueno, "   ", CLAVE).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores[0].campo").value("red"));
        guardar(dueno, "ñ".repeat(17), CLAVE).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores[0].campo").value("red"));
        guardar(dueno, "ñ".repeat(16), CLAVE).andExpect(status().isOk());

        String corta = "secreta";
        String larga = "x".repeat(64);
        String conTilde = "contraseñaSecreta";
        for (String clave : List.of(corta, larga, conTilde)) {
            String cuerpo = guardar(dueno, RED, clave).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errores[0].campo").value("clave"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(cuerpo).doesNotContain(clave);
        }
        // JSON mal formado: el mensaje de error tampoco la repite.
        String malFormado = mockMvc.perform(put("/api/negocio/wifi").with(con(dueno)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"red\": \"" + RED + "\", \"clave\": \"" + CLAVE.replace("\"", "\\\"") + "\""))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertThat(malFormado).doesNotContain("cafe;con:leche");

        assertThat(salida.getAll()).doesNotContain(corta, larga, conTilde, "cafe;con:leche");
        assertThat(new com.sant1sz.parche.dto.WifiNegocioRequest(RED, CLAVE).toString()).doesNotContain(CLAVE);
    }

    @Test
    @DisplayName("el personal recibe red, clave y el QR, que se lee como la red del negocio")
    void personal() throws Exception {
        guardar(dueno, RED, CLAVE).andExpect(status().isOk());
        for (Cookie quien : List.of(mesero, dueno, sesionDemo(UsuariosDemo.CORREO_COCINA))) {
            MvcResult r = mockMvc.perform(get("/api/personal/wifi").with(con(quien))).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.red").value(RED))
                    .andExpect(jsonPath("$.clave").value(CLAVE))
                    .andReturn();
            List<String> qr = JsonPath.read(r.getResponse().getContentAsString(), "$.qr");
            assertThat(leer(qr)).isEqualTo("WIFI:T:WPA;S:La Ceiba Clientes;P:cafe\\;con\\:leche\\\"2026;;");
        }

        // Otro negocio no tiene Wi-Fi: no recibe el de Café La Ceiba.
        Usuario otro = crearUsuario(Rol.MESERO, "otra-clave-larga");
        mockMvc.perform(get("/api/personal/wifi").with(con(ingresar(otro.getCorreo(), "otra-clave-larga"))))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("el comensal: la mesa pública nunca lleva la clave; solo el confirmado la recibe")
    void comensal() throws Exception {
        guardar(dueno, RED, CLAVE).andExpect(status().isOk());

        String publica = mockMvc.perform(get("/api/mesas/{token}", MESA_1)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(publica).doesNotContain(CLAVE).doesNotContain(RED);

        MvcResult entrada = mockMvc.perform(post("/api/mesas/{token}/comensales", MESA_1)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\": \"Ana\"}"))
                .andExpect(status().isOk()).andReturn();
        assertThat(entrada.getResponse().getContentAsString()).doesNotContain(CLAVE);
        Cookie ana = entrada.getResponse().getCookie(CookiesComensal.NOMBRE);
        long idAna = ((Number) JsonPath.read(entrada.getResponse().getContentAsString(), "$.yo.id")).longValue();
        long sesion = ((Number) JsonPath.read(entrada.getResponse().getContentAsString(), "$.idSesion")).longValue();

        String yo = mockMvc.perform(get("/api/comensal/yo").with(con(ana))).andExpect(status().isOk())
                .andExpect(jsonPath("$.hayWifi").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(yo).doesNotContain(CLAVE);
        mockMvc.perform(get("/api/comensal/wifi").with(con(ana))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("SIN_CONFIRMAR"));
        mockMvc.perform(get("/api/comensal/wifi")).andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/personal/sesiones/{id}/confirmar", sesion).with(con(mesero))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comensales\": [" + idAna + "]}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/comensal/wifi").with(con(ana))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.red").value(RED))
                .andExpect(jsonPath("$.clave").value(CLAVE))
                .andExpect(jsonPath("$.qr").isArray());

        mockMvc.perform(delete("/api/negocio/wifi").with(con(dueno))).andExpect(status().isOk());
        mockMvc.perform(get("/api/comensal/yo").with(con(ana))).andExpect(jsonPath("$.hayWifi").value(false));
        mockMvc.perform(get("/api/comensal/wifi").with(con(ana))).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("una red abierta: el QR va sin clave")
    void redAbierta() throws Exception {
        guardar(dueno, "Ceiba, abierta", null).andExpect(status().isOk());
        MvcResult r = mockMvc.perform(get("/api/personal/wifi").with(con(mesero))).andExpect(status().isOk())
                .andExpect(jsonPath("$.clave").doesNotExist()).andReturn();
        List<String> qr = JsonPath.read(r.getResponse().getContentAsString(), "$.qr");
        assertThat(leer(qr)).isEqualTo("WIFI:T:nopass;S:Ceiba\\, abierta;;");
    }

    // ---------------------------------------------------------------------------------------------

    private ResultActions guardar(Cookie quien, String red, String clave) throws Exception {
        String cuerpo = clave == null
                ? "{\"red\": \"" + red + "\"}"
                : "{\"red\": \"" + red + "\", \"clave\": \"" + clave.replace("\"", "\\\"") + "\"}";
        return mockMvc.perform(put("/api/negocio/wifi").with(con(quien)).contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    /** Dibuja los módulos como la web (4 de margen, 4 px por módulo) y lo lee con ZXing. */
    private static String leer(List<String> filas) throws Exception {
        int margen = 4;
        int escala = 4;
        int n = filas.size();
        assertThat(filas).allSatisfy(fila -> assertThat(fila).hasSize(n).matches("[01]+"));
        int lado = (n + 2 * margen) * escala;
        int[] pixeles = new int[lado * lado];
        for (int y = 0; y < lado; y++) {
            for (int x = 0; x < lado; x++) {
                int fila = y / escala - margen;
                int columna = x / escala - margen;
                boolean oscuro = fila >= 0 && fila < n && columna >= 0 && columna < n && filas.get(fila).charAt(columna) == '1';
                pixeles[y * lado + x] = oscuro ? 0xFF000000 : 0xFFFFFFFF;
            }
        }
        var imagen = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(lado, lado, pixeles)));
        return new QRCodeReader().decode(imagen).getText();
    }
}
