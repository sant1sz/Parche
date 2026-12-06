package com.sant1sz.parche.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.sant1sz.parche.IntegracionTest;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * La cookie de sesión es SameSite=Lax: el navegador la envía cuando se llega desde otro sitio con un
 * enlace (un GET de navegación), pero no en un POST, PUT, PATCH o DELETE iniciado desde otro sitio.
 * Eso protege contra CSRF solo si ningún GET cambia datos.
 *
 * <p>Esta prueba no puede saber qué hace cada endpoint, así que obliga a revisarlo: todo GET de la API
 * tiene que estar en la lista de abajo, y todo endpoint tiene que declarar su método HTTP. Al agregar
 * un GET nuevo, confirma que solo lee y agrégalo a la lista.
 */
@DisplayName("Ningún GET cambia datos (protección CSRF con SameSite=Lax)")
class GetSoloLecturaTest extends IntegracionTest {

    /** GETs revisados: solo leen datos. */
    private static final Set<String> GET_DE_SOLO_LECTURA = Set.of(
            "/api/negocios/{id}/menu",
            "/api/mesas/{token}",
            "/api/auth/yo",
            // Una sesión abandonada se trata como terminada al leer; solo se cierra al entrar (POST).
            "/api/comensal/yo",
            "/api/comensal/menu",
            "/api/comensal/mesa",
            "/api/personal/mesas",
            // Tiempo real: solo abren una conexión para recibir avisos; no cambian datos.
            "/api/comensal/eventos",
            "/api/personal/eventos",
            "/api/cocina/eventos",
            // La pantalla de la cocina: solo lee.
            "/api/cocina/pedidos",
            // La cuenta y la configuración de Bre-B: solo leen (la imagen del QR también).
            "/api/comensal/cuenta",
            "/api/comensal/cuenta/qr",
            "/api/negocio/pagos",
            "/api/negocio/pagos/qr",
            // Modo mesero: las mesas para "Abrir mesa" (una abandonada se cierra al abrir, que es POST) y el menú.
            "/api/personal/mesas/todas",
            "/api/personal/menu",
            // Saldos pendientes y el Wi-Fi: solo leen.
            "/api/personal/saldos",
            "/api/personal/wifi",
            "/api/comensal/wifi",
            "/api/negocio/wifi",
            // La clave pública VAPID para suscribirse a las notificaciones: solo lee la configuración.
            "/api/personal/push/clave");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rutas;

    @Test
    @DisplayName("todo GET de la API está revisado como de solo lectura")
    void todoGetEstaRevisado() {
        Set<String> gets = new TreeSet<>();
        rutas.getHandlerMethods().forEach((mapeo, metodo) -> {
            if (!esDeLaAplicacion(metodo.getBeanType())) {
                return;
            }
            if (mapeo.getMethodsCondition().getMethods().contains(RequestMethod.GET)) {
                gets.addAll(mapeo.getPatternValues());
            }
        });
        assertThat(gets).containsExactlyInAnyOrderElementsOf(GET_DE_SOLO_LECTURA);
    }

    @Test
    @DisplayName("todo endpoint declara su método HTTP (sin @RequestMapping que acepte cualquiera)")
    void todoEndpointDeclaraSuMetodo() {
        Set<String> sinMetodo = new TreeSet<>();
        rutas.getHandlerMethods().forEach((mapeo, metodo) -> {
            if (esDeLaAplicacion(metodo.getBeanType()) && mapeo.getMethodsCondition().getMethods().isEmpty()) {
                sinMetodo.addAll(mapeo.getPatternValues());
            }
        });
        assertThat(sinMetodo).isEmpty();
    }

    /** Controladores de Parche, sin los que solo existen en las pruebas (ControladorPruebas*). */
    private static boolean esDeLaAplicacion(Class<?> tipo) {
        return tipo.getPackageName().startsWith("com.sant1sz.parche")
                && !tipo.getSimpleName().startsWith("ControladorPruebas");
    }
}
