package com.sant1sz.parche.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Cabeceras de una conexión de tiempo real. */
final class RespuestasSse {

    private RespuestasSse() {
    }

    /**
     * {@code no-transform}: sin esto, el rewrite de Next comprime la respuesta y entrega los eventos
     * todos juntos al cerrar (lo midió el paso 0 del bloque 6). {@code X-Accel-Buffering: no}: lo mismo
     * para nginx, si el proxy de producción lo es.
     */
    static ResponseEntity<SseEmitter> de(SseEmitter emisor) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noCache().noTransform())
                .header("X-Accel-Buffering", "no")
                .body(emisor);
    }
}
