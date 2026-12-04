package com.sant1sz.parche.service;

import com.sant1sz.parche.config.ComensalActual;
import com.sant1sz.parche.config.UsuarioAutenticado;
import com.sant1sz.parche.dto.WifiNegocioRequest;
import com.sant1sz.parche.dto.WifiNegocioResponse;
import com.sant1sz.parche.dto.WifiResponse;
import com.sant1sz.parche.exception.ConflictoException;
import com.sant1sz.parche.exception.DatoInvalidoException;
import com.sant1sz.parche.exception.RecursoNoEncontradoException;
import com.sant1sz.parche.model.Comensal;
import com.sant1sz.parche.model.Negocio;
import com.sant1sz.parche.repository.ComensalRepository;
import com.sant1sz.parche.repository.NegocioRepository;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El Wi-Fi para los clientes: el dueño lo configura, y lo reciben los comensales confirmados de una
 * sesión vigente y el personal del negocio, con el código QR para conectarse sin escribir la clave.
 * La clave nunca va en un endpoint público ni en los mensajes de error: es la de la red de invitados,
 * no una credencial del sistema, pero no se reparte de más.
 */
@Service
public class WifiService {

    /** El nombre de una red Wi-Fi tiene hasta 32 bytes. */
    static final int RED_MAXIMO_BYTES = 32;
    /** WPA: de 8 a 63 caracteres ASCII imprimibles. */
    static final int CLAVE_MINIMO = 8;
    static final int CLAVE_MAXIMO = 63;

    private final NegocioRepository negocios;
    private final ComensalRepository comensales;

    public WifiService(NegocioRepository negocios, ComensalRepository comensales) {
        this.negocios = negocios;
        this.comensales = comensales;
    }

    // ---------------------------------------------------------------------------------------------
    // El dueño

    @Transactional(readOnly = true)
    public WifiNegocioResponse obtener(UsuarioAutenticado usuario) {
        Negocio negocio = negocio(usuario.idNegocio());
        return new WifiNegocioResponse(negocio.getWifiRed(), negocio.getWifiClave(), negocio.isDemo());
    }

    @Transactional
    public WifiNegocioResponse guardar(UsuarioAutenticado usuario, WifiNegocioRequest solicitud) {
        // Sin recortar: el nombre de una red puede empezar o terminar con espacios, y el QR tiene que ser exacto.
        String red = solicitud.red() == null ? "" : solicitud.red();
        if (red.isBlank()) {
            throw new DatoInvalidoException("red", "Escribe el nombre de la red.");
        }
        if (red.getBytes(StandardCharsets.UTF_8).length > RED_MAXIMO_BYTES) {
            throw new DatoInvalidoException("red",
                    "El nombre de la red puede tener hasta 32 caracteres (las tildes y la ñ cuentan doble).");
        }
        // La clave no se recorta: un espacio al final puede ser parte de ella. Vacía es una red abierta.
        String clave = solicitud.clave() == null || solicitud.clave().isEmpty() ? null : solicitud.clave();
        if (clave != null && (clave.length() < CLAVE_MINIMO || clave.length() > CLAVE_MAXIMO)) {
            throw new DatoInvalidoException("clave",
                    "La clave tiene que tener entre 8 y 63 caracteres. Déjala vacía si la red no tiene clave.");
        }
        if (clave != null && !clave.chars().allMatch(c -> c >= 0x20 && c <= 0x7E)) {
            throw new DatoInvalidoException("clave", "La clave solo puede tener letras sin tilde, números, espacios y signos.");
        }
        negocio(usuario.idNegocio()).cambiarWifi(red, clave);
        return obtener(usuario);
    }

    @Transactional
    public WifiNegocioResponse borrar(UsuarioAutenticado usuario) {
        negocio(usuario.idNegocio()).cambiarWifi(null, null);
        return obtener(usuario);
    }

    // ---------------------------------------------------------------------------------------------
    // Compartir el Wi-Fi

    /** Para el personal del negocio (mesero, cocina o dueño). */
    @Transactional(readOnly = true)
    public WifiResponse paraPersonal(UsuarioAutenticado usuario) {
        return compartir(negocio(usuario.idNegocio()));
    }

    /** Para un comensal confirmado en su mesa: quien no está confirmado no la recibe. */
    @Transactional(readOnly = true)
    public WifiResponse paraComensal(ComensalActual actual) {
        if (!comensales.findById(actual.idComensal()).map(Comensal::confirmado).orElse(false)) {
            throw ConflictoException.sinConfirmar();
        }
        return compartir(negocio(actual.idNegocio()));
    }

    /** Si el negocio tiene Wi-Fi para clientes (sin la red ni la clave): para mostrar "Compartir el Wi-Fi". */
    @Transactional(readOnly = true)
    public boolean tieneWifi(Long idNegocio) {
        return negocio(idNegocio).getWifiRed() != null;
    }

    private static WifiResponse compartir(Negocio negocio) {
        if (negocio.getWifiRed() == null) {
            throw new RecursoNoEncontradoException("Este local no tiene Wi-Fi para clientes.");
        }
        return new WifiResponse(negocio.getWifiRed(), negocio.getWifiClave(),
                QrWifi.modulos(negocio.getWifiRed(), negocio.getWifiClave()));
    }

    private Negocio negocio(Long idNegocio) {
        return negocios.findById(idNegocio).orElseThrow();
    }
}
