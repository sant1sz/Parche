package com.sant1sz.parche.controller;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.PagosNegocioRequest;
import com.sant1sz.parche.dto.PagosNegocioResponse;
import com.sant1sz.parche.model.QrPago;
import com.sant1sz.parche.service.NegocioPagosService;
import jakarta.validation.Valid;
import java.io.IOException;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Cómo cobra el negocio por Bre-B (solo el dueño, de su propio negocio). */
@RestController
@RequestMapping("/api/negocio/pagos")
@PreAuthorize("hasRole('DUENO')")
public class NegocioPagosController {

    private final NegocioPagosService pagos;

    public NegocioPagosController(NegocioPagosService pagos) {
        this.pagos = pagos;
    }

    @GetMapping
    public PagosNegocioResponse obtener(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return pagos.obtener(usuario);
    }

    @PutMapping
    public PagosNegocioResponse guardar(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @Valid @RequestBody PagosNegocioRequest solicitud) {
        return pagos.guardar(usuario, solicitud);
    }

    /** La imagen del QR que dio el banco: PNG, JPEG o WebP de hasta 1 MB, en el campo "archivo". */
    @PutMapping(path = "/qr", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PagosNegocioResponse guardarQr(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @RequestParam("archivo") MultipartFile archivo)
            throws IOException {
        return pagos.guardarQr(usuario, archivo.getBytes());
    }

    @DeleteMapping("/qr")
    public PagosNegocioResponse borrarQr(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return pagos.borrarQr(usuario);
    }

    @GetMapping("/qr")
    public ResponseEntity<byte[]> qr(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        QrPago qr = pagos.qr(usuario);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(qr.getTipoContenido()))
                .cacheControl(CacheControl.noCache().cachePrivate())
                .body(qr.getContenido());
    }
}
