package com.sant1sz.parche.controller;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.DarPorPerdidoRequest;
import com.sant1sz.parche.dto.SaldoPendienteResponse;
import com.sant1sz.parche.service.CuentaService;
import com.sant1sz.parche.service.SaldosService;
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

/**
 * "Saldos pendientes": mesas cerradas con plata pendiente. Cobrarlas es con los endpoints de siempre
 * ("Registrar pago", confirmar y "No llegó"); darlas por perdidas, solo el dueño.
 */
@RestController
@RequestMapping("/api/personal")
@PreAuthorize("hasAnyRole('MESERO', 'DUENO')")
public class SaldosController {

    private final SaldosService saldos;
    private final CuentaService cuentas;

    public SaldosController(SaldosService saldos, CuentaService cuentas) {
        this.saldos = saldos;
        this.cuentas = cuentas;
    }

    /** Las mesas cerradas con plata pendiente de los últimos 30 días, de la más reciente a la más antigua. */
    @GetMapping("/saldos")
    public List<SaldoPendienteResponse> listar(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return saldos.listar(usuario);
    }

    /** "Dar por perdido": solo el dueño. Queda registrado quién, cuándo y cuánto. */
    @PostMapping("/sesiones/{idSesion}/saldo/perdido")
    @PreAuthorize("hasRole('DUENO')")
    public ResponseEntity<Void> darPorPerdido(
            @AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable Long idSesion,
            @Valid @RequestBody DarPorPerdidoRequest solicitud) {
        cuentas.darPorPerdido(usuario, idSesion, solicitud.montoVisto());
        return ResponseEntity.noContent().build();
    }
}
