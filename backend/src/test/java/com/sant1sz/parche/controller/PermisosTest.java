package com.sant1sz.parche.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sant1sz.parche.IntegracionTest;
import com.sant1sz.parche.config.UsuariosDemo;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Qué puede hacer cada quien: rutas públicas, rutas con sesión y rutas por rol. */
@DisplayName("Permisos")
class PermisosTest extends IntegracionTest {

    @Test
    @DisplayName("el menú y la mesa siguen siendo públicos")
    void rutasPublicas() throws Exception {
        mockMvc.perform(get("/api/negocios/{id}/menu", idCafeLaCeiba())).andExpect(status().isOk());
        mockMvc.perform(get("/api/mesas/{token}", "hGo0Aj_ObuejR_d4UPJumA")).andExpect(status().isOk());
        // HEAD (cachés, vistas previas de enlaces) también es público.
        mockMvc.perform(head("/api/negocios/{id}/menu", idCafeLaCeiba())).andExpect(status().isOk());
        mockMvc.perform(head("/api/mesas/{token}", "hGo0Aj_ObuejR_d4UPJumA")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("sin sesión, cualquier otra ruta responde 401, exista o no")
    void sinSesion() throws Exception {
        for (String ruta : new String[] {"/api/pruebas-seguridad/con-sesion", "/api/no-existe"}) {
            mockMvc.perform(get(ruta))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        }
    }

    @Test
    @DisplayName("un rol sin permiso recibe 403 con el cuerpo de error uniforme")
    void rolSinPermiso() throws Exception {
        Cookie mesero = sesionDemo(UsuariosDemo.CORREO_MESERO);

        mockMvc.perform(get("/api/pruebas-seguridad/con-sesion").with(con(mesero))).andExpect(status().isOk());
        mockMvc.perform(get("/api/pruebas-seguridad/solo-dueno").with(con(mesero)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Acceso denegado"))
                .andExpect(jsonPath("$.detail").value("No tienes permiso para hacer esta operación."))
                .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"))
                .andExpect(jsonPath("$.instance").value("/api/pruebas-seguridad/solo-dueno"));
        mockMvc.perform(get("/api/pruebas-seguridad/cocina-o-mesero").with(con(mesero))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("cada rol entra solo donde le corresponde")
    void cadaRol() throws Exception {
        Cookie dueno = sesionDemo(UsuariosDemo.CORREO_DUENO);
        Cookie cocina = sesionDemo(UsuariosDemo.CORREO_COCINA);

        mockMvc.perform(get("/api/pruebas-seguridad/solo-dueno").with(con(dueno))).andExpect(status().isOk());
        mockMvc.perform(get("/api/pruebas-seguridad/cocina-o-mesero").with(con(dueno))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/pruebas-seguridad/solo-dueno").with(con(cocina))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/pruebas-seguridad/cocina-o-mesero").with(con(cocina))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("con sesión, una ruta que no existe responde 404")
    void rutaInexistenteConSesion() throws Exception {
        mockMvc.perform(get("/api/no-existe").with(con(sesionDemo(UsuariosDemo.CORREO_DUENO))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RECURSO_NO_ENCONTRADO"));
    }
}
