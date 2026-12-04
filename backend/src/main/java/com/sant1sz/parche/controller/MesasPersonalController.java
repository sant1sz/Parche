package com.sant1sz.parche.controller;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.CerrarMesaRequest;
import com.sant1sz.parche.dto.ConfirmarComensalesRequest;
import com.sant1sz.parche.dto.MesaPersonalResponse;
import com.sant1sz.parche.dto.PagoRequest;
import com.sant1sz.parche.dto.RetirarComensalRequest;
import com.sant1sz.parche.model.Pedido;
import com.sant1sz.parche.service.CocinaService;
import com.sant1sz.parche.service.CuentaService;
import com.sant1sz.parche.service.LlamadoService;
import com.sant1sz.parche.service.MesasPersonalService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Las mesas abiertas del negocio, para meseros y dueños. */
@RestController
@RequestMapping("/api/personal")
@PreAuthorize("hasAnyRole('MESERO', 'DUENO')")
public class MesasPersonalController {

    private final MesasPersonalService mesas;
    private final CocinaService cocina;
    private final CuentaService cuentas;
    private final LlamadoService llamados;

    public MesasPersonalController(MesasPersonalService mesas, CocinaService cocina, CuentaService cuentas, LlamadoService llamados) {
        this.mesas = mesas;
        this.cocina = cocina;
        this.cuentas = cuentas;
        this.llamados = llamados;
    }

    /** "Voy": los demás ven quién va. Responde la mesa del llamado. */
    @PostMapping("/llamados/{idLlamado}/voy")
    public MesaPersonalResponse voy(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long idLlamado) {
        return mesas.mesa(usuario, llamados.voy(usuario, idLlamado));
    }

    /** "Atendido", con o sin "Voy" antes. Responde la mesa del llamado. */
    @PostMapping("/llamados/{idLlamado}/atendido")
    public MesaPersonalResponse atendido(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long idLlamado) {
        return mesas.mesa(usuario, llamados.atendido(usuario, idLlamado));
    }

    /** El mesero recibió el dinero de un pago avisado. Responde la mesa actualizada. */
    @PostMapping("/pagos/{idPago}/confirmar")
    public MesaPersonalResponse confirmarPago(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long idPago) {
        return mesas.mesa(usuario, cuentas.confirmar(usuario, idPago));
    }

    /** "No llegó": el pago pasa al historial y sus partes vuelven a "Sin pagar". */
    @PostMapping("/pagos/{idPago}/rechazar")
    public MesaPersonalResponse rechazarPago(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long idPago) {
        return mesas.mesa(usuario, cuentas.rechazar(usuario, idPago));
    }

    /** El mesero cobra directamente unas partes: el pago queda confirmado. */
    @PostMapping("/sesiones/{idSesion}/pagos")
    public MesaPersonalResponse registrarPago(
            @AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long idSesion,
            @Valid @RequestBody PagoRequest solicitud) {
        cuentas.registrar(usuario, idSesion, solicitud);
        return mesas.mesa(usuario, idSesion);
    }

    /** "Reabrir la cuenta": la mesa vuelve a poder pedir. */
    @PostMapping("/sesiones/{idSesion}/reabrir")
    public MesaPersonalResponse reabrir(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long idSesion) {
        cuentas.reabrir(usuario, idSesion);
        return mesas.mesa(usuario, idSesion);
    }

    /** El mesero llevó a la mesa un pedido listo. Responde la mesa actualizada. */
    @PostMapping("/pedidos/{idPedido}/entregado")
    public MesaPersonalResponse entregado(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long idPedido) {
        Pedido pedido = cocina.entregar(usuario, idPedido);
        return mesas.mesa(usuario, pedido.getIdSesion());
    }

    /** Cancela un pedido que todavía no está listo. La cocina lo ve tachado hasta "Entendido". */
    @PostMapping("/pedidos/{idPedido}/cancelar")
    public MesaPersonalResponse cancelar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long idPedido) {
        Pedido pedido = cocina.cancelar(usuario, idPedido);
        return mesas.mesa(usuario, pedido.getIdSesion());
    }

    @GetMapping("/mesas")
    public List<MesaPersonalResponse> mesas(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return mesas.listar(usuario);
    }

    /**
     * Confirma que estas personas están en la mesa: sus pedidos empiezan a llegar a la cocina. En una mesa
     * que lleva más de 2 horas sin actividad y tiene algo pendiente responde 409 (PENDIENTES_DE_ANTES),
     * salvo que el mesero ya lo haya revisado ({@code revisado}).
     */
    @PostMapping("/sesiones/{idSesion}/confirmar")
    public MesaPersonalResponse confirmar(
            @AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long idSesion,
            @Valid @RequestBody ConfirmarComensalesRequest solicitud) {
        return mesas.confirmar(usuario, idSesion, solicitud.comensales(), Boolean.TRUE.equals(solicitud.revisado()));
    }

    /**
     * "No está en la mesa": su lugar deja de valer de inmediato. Lleva lo que vio el mesero en el aviso
     * (pedidos, carrito y si estaba confirmada); si cambió, responde 409 (MONTO_DESACTUALIZADO) y no
     * quita a nadie.
     */
    @PostMapping("/sesiones/{idSesion}/comensales/{idComensal}/retirar")
    public MesaPersonalResponse retirar(
            @AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long idSesion,
            @PathVariable Long idComensal,
            @Valid @RequestBody RetirarComensalRequest solicitud) {
        return mesas.retirar(usuario, idSesion, idComensal, solicitud);
    }

    /**
     * Cierra la mesa. Con consumo sin pagar, pagos por confirmar o pedidos sin entregar responde 409
     * (CIERRE_CON_PENDIENTES) con la lista; {@code { "forzar": true }} la cierra igual.
     */
    @PostMapping("/sesiones/{idSesion}/cerrar")
    public ResponseEntity<Void> cerrar(
            @AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long idSesion,
            @RequestBody(required = false) CerrarMesaRequest solicitud) {
        mesas.cerrar(usuario, idSesion, solicitud != null && Boolean.TRUE.equals(solicitud.forzar()));
        return ResponseEntity.noContent().build();
    }
}
