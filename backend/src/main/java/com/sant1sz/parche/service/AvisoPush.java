package com.sant1sz.parche.service;

import com.sant1sz.parche.model.Rol;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Set;

/**
 * Algo que el personal tiene que saber aunque tenga el celular bloqueado. Los servicios lo publican
 * dentro de su transacción y {@link PushService} lo envía después del commit, en otro hilo: nunca se
 * avisa de algo que se deshizo, y un servicio de push lento o caído nunca frena ni rompe la acción.
 *
 * <p>El mensaje dice solo la mesa y qué pasó ("Mesa 4", "Llamado al mesero"): sin nombres ni montos,
 * porque se ve en la pantalla bloqueada.
 */
public record AvisoPush(Long idNegocio, Long idSesion, Tipo tipo) {

    private static final Set<Rol> MESEROS = EnumSet.of(Rol.MESERO, Rol.DUENO);
    private static final Set<Rol> COCINA = EnumSet.of(Rol.COCINA, Rol.DUENO);
    private static final String MESAS = "/personal/mesas";

    /**
     * Qué pasó, a quién le llega y cómo se entrega. {@code etiqueta}: la notificación nueva de la misma
     * mesa y etiqueta reemplaza a la anterior (el recordatorio reemplaza al llamado). {@code urgente}: el
     * servicio de push la entrega aunque el celular esté ahorrando batería. {@code vida}: después de eso,
     * si el celular no estaba conectado, ya no se entrega.
     */
    public enum Tipo {
        LLAMADO("Llamado al mesero", "llamado", MESEROS, MESAS, true, Duration.ofMinutes(5)),
        RECORDATORIO("Siguen esperando al mesero", "llamado", MESEROS, MESAS, true, Duration.ofMinutes(5)),
        POR_CONFIRMAR("Alguien espera confirmación", "confirmar", MESEROS, MESAS, true, Duration.ofMinutes(5)),
        PAGO_POR_CONFIRMAR("Pago por confirmar", "pago", MESEROS, MESAS, false, Duration.ofMinutes(10)),
        PEDIDO_NUEVO("Pedido nuevo", "pedido", COCINA, "/personal/cocina", false, Duration.ofMinutes(10));

        private final String texto;
        private final String etiqueta;
        private final Set<Rol> roles;
        private final String abrir;
        private final boolean urgente;
        private final Duration vida;

        Tipo(String texto, String etiqueta, Set<Rol> roles, String abrir, boolean urgente, Duration vida) {
            this.texto = texto;
            this.etiqueta = etiqueta;
            this.roles = roles;
            this.abrir = abrir;
            this.urgente = urgente;
            this.vida = vida;
        }

        public String texto() {
            return texto;
        }

        public String etiqueta(int numeroMesa) {
            return "mesa-" + numeroMesa + "-" + etiqueta;
        }

        public Set<Rol> roles() {
            return roles;
        }

        /** La pantalla que abre la notificación al tocarla. */
        public String abrir() {
            return abrir;
        }

        public boolean urgente() {
            return urgente;
        }

        public Duration vida() {
            return vida;
        }
    }
}
