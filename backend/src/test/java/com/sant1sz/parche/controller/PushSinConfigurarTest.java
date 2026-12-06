package com.sant1sz.parche.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sant1sz.parche.IntegracionTest;
import com.sant1sz.parche.config.UsuariosDemo;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/**
 * Sin claves VAPID (el caso de quien corre la demo sin configurarlas): el push está apagado. La web no
 * lo ofrece porque la clave llega null, y guardar o probar responde 409. Nada más cambia: los llamados
 * y los pedidos siguen funcionando igual (lo prueban las demás pruebas, que corren sin claves).
 */
@DisplayName("Notificaciones push sin configurar")
class PushSinConfigurarTest extends IntegracionTest {

    private static final String SUSCRIPCION = """
            {"endpoint": "https://fcm.googleapis.com/fcm/send/abc",
             "keys": {"p256dh": "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4",
                      "auth": "BTBZMqHH6r4Tts7J_aSIgg"}}
            """;

    @Test
    @DisplayName("la clave es null, y activar o probar responde 409 PUSH_SIN_CONFIGURAR")
    void apagado() throws Exception {
        Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);
        mockMvc.perform(get("/api/personal/push/clave").with(con(mesero)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clavePublica").doesNotExist());
        mockMvc.perform(put("/api/personal/push").with(con(mesero)).contentType(MediaType.APPLICATION_JSON).content(SUSCRIPCION))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("PUSH_SIN_CONFIGURAR"));
        mockMvc.perform(post("/api/personal/push/prueba").with(con(mesero)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\": \"https://fcm.googleapis.com/fcm/send/abc\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("sin sesión, 401")
    void sinSesion() throws Exception {
        mockMvc.perform(get("/api/personal/push/clave")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/personal/push").contentType(MediaType.APPLICATION_JSON).content(SUSCRIPCION))
                .andExpect(status().isUnauthorized());
    }
}
