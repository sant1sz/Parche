package com.sant1sz.parche.controller;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.ConfirmarComensalesRequest;
import com.sant1sz.parche.dto.MesaPersonalResponse;
import com.sant1sz.parche.dto.RetirarComensalRequest;
import com.sant1sz.parche.model.Pedido;
import com.sant1sz.parche.service.CocinaService;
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

    public MesasPersonalController(MesasPersonalService mesas, CocinaService cocina) {
        this.mesas = mesas;
        this.cocina = cocina;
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

    /** Confirma que estas personas están en la mesa: sus pedidos empiezan a llegar a la cocina. */
    @PostMapping("/sesiones/{idSesion}/confirmar")
    public MesaPersonalResponse confirmar(
            @AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long idSesion,
            @Valid @RequestBody ConfirmarComensalesRequest solicitud) {
        return mesas.confirmar(usuario, idSesion, solicitud.comensales());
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

    @PostMapping("/sesiones/{idSesion}/cerrar")
    public ResponseEntity<Void> cerrar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long idSesion) {
        mesas.cerrar(usuario, idSesion);
        return ResponseEntity.noContent().build();
    }
}
