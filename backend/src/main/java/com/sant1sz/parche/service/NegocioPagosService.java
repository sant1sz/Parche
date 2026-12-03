package com.sant1sz.parche.service;

import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.PagosNegocioRequest;
import com.sant1sz.parche.dto.PagosNegocioResponse;
import com.sant1sz.parche.exception.DatoInvalidoException;
import com.sant1sz.parche.exception.RecursoNoEncontradoException;
import com.sant1sz.parche.model.Negocio;
import com.sant1sz.parche.model.QrPago;
import com.sant1sz.parche.repository.NegocioRepository;
import com.sant1sz.parche.repository.QrPagoRepository;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cómo cobra el negocio por Bre-B: su llave, el titular y la imagen del QR que le dio su banco. Solo
 * el dueño, y siempre de su propio negocio (sale de la sesión). No se genera ningún QR.
 */
@Service
public class NegocioPagosService {

    private final NegocioRepository negocios;
    private final QrPagoRepository qrs;

    public NegocioPagosService(NegocioRepository negocios, QrPagoRepository qrs) {
        this.negocios = negocios;
        this.qrs = qrs;
    }

    @Transactional(readOnly = true)
    public PagosNegocioResponse obtener(UsuarioAutenticado usuario) {
        Negocio negocio = negocio(usuario);
        Optional<QrPago> qr = qrs.findById(negocio.getId());
        return new PagosNegocioResponse(negocio.getBrebLlave(), negocio.getBrebTitular(), qr.isPresent(),
                qr.map(QrPago::getActualizadoEn).orElse(null), negocio.isDemo());
    }

    @Transactional
    public PagosNegocioResponse guardar(UsuarioAutenticado usuario, PagosNegocioRequest solicitud) {
        negocio(usuario).cambiarBreb(solicitud.llave(), solicitud.titular());
        return obtener(usuario);
    }

    /**
     * Guarda la imagen del QR. El tipo sale de los primeros bytes del archivo, no de lo que dice el
     * navegador: un archivo con otra extensión o cualquier otra cosa se rechaza.
     */
    @Transactional
    public PagosNegocioResponse guardarQr(UsuarioAutenticado usuario, byte[] contenido) {
        if (contenido == null || contenido.length == 0) {
            throw new DatoInvalidoException("archivo", "Elige la imagen del QR.");
        }
        if (contenido.length > QrPago.TAMANO_MAXIMO) {
            throw new DatoInvalidoException("archivo", "La imagen no puede pesar más de 1 MB.");
        }
        String tipo = tipoDeImagen(contenido)
                .orElseThrow(() -> new DatoInvalidoException("archivo", "La imagen tiene que ser PNG, JPEG o WebP."));
        Long idNegocio = negocio(usuario).getId();
        qrs.findById(idNegocio).ifPresentOrElse(
                qr -> qr.reemplazar(tipo, contenido),
                () -> qrs.save(new QrPago(idNegocio, tipo, contenido)));
        return obtener(usuario);
    }

    @Transactional
    public PagosNegocioResponse borrarQr(UsuarioAutenticado usuario) {
        qrs.deleteById(negocio(usuario).getId());
        return obtener(usuario);
    }

    @Transactional(readOnly = true)
    public QrPago qr(UsuarioAutenticado usuario) {
        return qrs.findById(usuario.idNegocio())
                .orElseThrow(() -> new RecursoNoEncontradoException("Todavía no has subido el QR."));
    }

    /** PNG, JPEG o WebP por su firma de bytes. */
    static Optional<String> tipoDeImagen(byte[] b) {
        if (empieza(b, new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A})) {
            return Optional.of("image/png");
        }
        if (empieza(b, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
            return Optional.of("image/jpeg");
        }
        if (b.length >= 12 && empieza(b, "RIFF".getBytes(StandardCharsets.US_ASCII))
                && Arrays.equals(Arrays.copyOfRange(b, 8, 12), "WEBP".getBytes(StandardCharsets.US_ASCII))) {
            return Optional.of("image/webp");
        }
        return Optional.empty();
    }

    private static boolean empieza(byte[] b, byte[] firma) {
        return b.length >= firma.length && Arrays.equals(Arrays.copyOf(b, firma.length), firma);
    }

    private Negocio negocio(UsuarioAutenticado usuario) {
        return negocios.findById(usuario.idNegocio()).orElseThrow();
    }
}
