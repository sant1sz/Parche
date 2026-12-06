package com.sant1sz.parche.service;

import com.sant1sz.parche.config.ComensalActual;
import com.sant1sz.parche.dto.MesaResponse;
import com.sant1sz.parche.dto.NegocioResumenResponse;
import com.sant1sz.parche.dto.SesionComensalResponse;
import com.sant1sz.parche.exception.ComensalSinSesionException;
import com.sant1sz.parche.exception.ConflictoException;
import com.sant1sz.parche.exception.DatoInvalidoException;
import com.sant1sz.parche.exception.RecursoNoEncontradoException;
import com.sant1sz.parche.model.Comensal;
import com.sant1sz.parche.model.EstadoSesion;
import com.sant1sz.parche.model.Mesa;
import com.sant1sz.parche.model.SesionMesa;
import com.sant1sz.parche.repository.ComensalRepository;
import com.sant1sz.parche.repository.MesaRepository;
import com.sant1sz.parche.repository.SesionMesaRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La mesa vista por los clientes: escanear el QR, entrar como comensal y recuperar el lugar.
 *
 * <p>Las sesiones abandonadas (ver {@link InactividadService}) se cierran solas cuando alguien entra a
 * la mesa. Las lecturas no cambian datos: una sesión abandonada simplemente se trata como terminada.
 */
@Service
public class MesaService {

    public static final int MAXIMO_COMENSALES = 20;
    /** Personas sin confirmar a la vez: con una foto del QR no se puede llenar la mesa. */
    public static final int MAXIMO_POR_CONFIRMAR = 10;
    private static final String MESA_NO_ENCONTRADA = "No encontramos esta mesa. Pide ayuda al personal del lugar.";
    private static final Locale ESPANOL = Locale.forLanguageTag("es-CO");
    /** Partículas que van en minúscula en medio de un nombre, si se escribieron en minúscula. */
    private static final Set<String> PARTICULAS = Set.of("de", "del", "la", "las", "los", "y", "e");

    private final MesaRepository mesas;
    private final SesionMesaRepository sesiones;
    private final ComensalRepository comensales;
    private final LlamadoService llamados;
    private final InactividadService inactividad;
    private final ApplicationEventPublisher avisos;
    private final WifiService wifi;
    private final Clock reloj;

    public MesaService(
            MesaRepository mesas,
            SesionMesaRepository sesiones,
            ComensalRepository comensales,
            LlamadoService llamados,
            InactividadService inactividad,
            ApplicationEventPublisher avisos,
            WifiService wifi,
            Clock reloj) {
        this.mesas = mesas;
        this.sesiones = sesiones;
        this.comensales = comensales;
        this.llamados = llamados;
        this.inactividad = inactividad;
        this.avisos = avisos;
        this.wifi = wifi;
        this.reloj = reloj;
    }

    /** Resultado de entrar a la mesa: el token (va en la cookie) y la mesa vista por el nuevo comensal. */
    public record Ingreso(String token, SesionComensalResponse mesa) {
    }

    /** Resuelve el token del QR o NFC de una mesa. Las mesas o negocios inactivos no se encuentran. */
    @Transactional(readOnly = true)
    public MesaResponse obtenerPorToken(String token) {
        Mesa mesa = mesas.buscarActivaPorToken(token)
                .orElseThrow(() -> new RecursoNoEncontradoException(MESA_NO_ENCONTRADA));
        boolean cuentaPedida = sesionVigente(mesa.getId(), reloj.instant())
                .map(sesion -> sesion.getEstado() == EstadoSesion.CUENTA_PEDIDA)
                .orElse(false);
        return new MesaResponse(mesa.getId(), mesa.getNumero(), cuentaPedida, NegocioResumenResponse.de(mesa.getNegocio()));
    }

    /**
     * La persona entra a la mesa con su nombre: se une a la sesión vigente o abre una nueva. Si la
     * sesión de la mesa estaba abandonada, la cierra por inactividad y abre otra.
     */
    @Transactional
    public Ingreso unirse(String tokenMesa, String nombre) {
        Instant ahora = reloj.instant();
        Mesa mesa = mesas.buscarActivaPorToken(tokenMesa)
                .orElseThrow(() -> new RecursoNoEncontradoException(MESA_NO_ENCONTRADA));
        mesas.bloquear(mesa.getId());

        SesionMesa sesion = sesionVigenteBloqueada(mesa.getId(), ahora);
        if (sesion == null) {
            sesion = sesiones.saveAndFlush(new SesionMesa(mesa.getNegocio().getId(), mesa.getId(), ahora));
        }

        String nombreLimpio = limpiarNombre(nombre);
        if (comensales.countByIdSesionAndRetiradoEnIsNull(sesion.getId()) >= MAXIMO_COMENSALES) {
            throw ConflictoException.mesaLlena(MAXIMO_COMENSALES);
        }
        if (comensales.countByIdSesionAndConfirmadoEnIsNullAndRetiradoEnIsNull(sesion.getId()) >= MAXIMO_POR_CONFIRMAR) {
            throw ConflictoException.muchosPorConfirmar(MAXIMO_POR_CONFIRMAR);
        }
        short orden = (short) (comensales.ultimoOrden(sesion.getId()).intValue() + 1);
        String token = TokensComensal.generar();
        Comensal comensal = comensales.save(new Comensal(
                sesion.getIdNegocio(), sesion.getId(), nombreLimpio, orden, TokensComensal.hash(token), ahora));
        // Un ingreso no es actividad: quien entra todavía no está confirmado. Así, ingresos repetidos
        // desde una foto del QR no mantienen viva una sesión, y un grupo nuevo que escanea una mesa
        // quieta no borra la marca "revisar" antes de que el mesero vea los pendientes de antes.

        avisos.publishEvent(new AvisoTiempoReal.CambioEnMesa(sesion.getIdNegocio(), sesion.getId()));
        avisos.publishEvent(new AvisoPush(sesion.getIdNegocio(), sesion.getId(), AvisoPush.Tipo.POR_CONFIRMAR));

        ComensalActual actual = new ComensalActual(
                comensal.getId(), sesion.getId(), mesa.getId(), mesa.getNumero(), NegocioResumenResponse.de(mesa.getNegocio()));
        return new Ingreso(token, vista(actual, sesion));
    }

    /**
     * El comensal del token, si todavía tiene lugar: no fue retirado y su sesión sigue vigente. Si
     * no, lanza {@link ComensalSinSesionException} con un mensaje neutro para la interfaz.
     */
    @Transactional(readOnly = true)
    public ComensalActual autenticar(String token) {
        if (token == null || token.isBlank()) {
            throw ComensalSinSesionException.sinMesa();
        }
        Comensal comensal = comensales.findByTokenHash(TokensComensal.hash(token))
                .orElseThrow(ComensalSinSesionException::yaNoEstas);
        return lugar(comensal);
    }

    /**
     * De estos comensales, los que todavía tienen lugar (mismas reglas que {@link #autenticar}). Lo usa
     * el latido del tiempo real para cortar las conexiones de quien ya no está. No cambia datos.
     */
    @Transactional(readOnly = true)
    public Set<Long> lugaresVigentes(Collection<Long> idsComensal) {
        if (idsComensal.isEmpty()) {
            return Set.of();
        }
        // Cuatro consultas en total, sin importar cuántos comensales: el latido revisa a todos a la vez.
        List<Comensal> todos = comensales.findAllById(idsComensal).stream().filter(c -> !c.retirado()).toList();
        Set<Long> idsSesion = todos.stream().map(Comensal::getIdSesion).collect(Collectors.toSet());
        Map<Long, SesionMesa> sesionesPorId = sesiones.findAllById(idsSesion).stream()
                .collect(Collectors.toMap(SesionMesa::getId, Function.identity()));
        Instant ahora = reloj.instant();
        // Las cerradas ya quedan fuera abajo: no hace falta revisarles la inactividad.
        Set<Long> abandonadas = inactividad.abandonadas(
                sesionesPorId.values().stream().filter(SesionMesa::activa).toList(), ahora);
        Map<Long, Mesa> mesasPorId = mesas.buscarConNegocio(sesionesPorId.values().stream().map(SesionMesa::getIdMesa).toList())
                .stream()
                .collect(Collectors.toMap(Mesa::getId, Function.identity()));
        Set<Long> vigentes = new HashSet<>();
        for (Comensal comensal : todos) {
            SesionMesa sesion = sesionesPorId.get(comensal.getIdSesion());
            if (sesion == null || !sesion.activa() || abandonadas.contains(sesion.getId())) {
                continue;
            }
            Mesa mesa = mesasPorId.get(sesion.getIdMesa());
            if (mesa != null && mesa.isActiva() && mesa.getNegocio().isActivo()) {
                vigentes.add(comensal.getId());
            }
        }
        return vigentes;
    }

    private ComensalActual lugar(Comensal comensal) {
        if (comensal.retirado()) {
            throw ComensalSinSesionException.yaNoEstas();
        }
        SesionMesa sesion = sesiones.findById(comensal.getIdSesion()).orElseThrow(ComensalSinSesionException::yaNoEstas);
        if (!sesion.activa()) {
            throw ComensalSinSesionException.mesaCerrada();
        }
        if (abandonada(sesion, reloj.instant())) {
            throw ComensalSinSesionException.mesaInactiva();
        }
        Mesa mesa = mesas.findById(sesion.getIdMesa()).orElseThrow(ComensalSinSesionException::yaNoEstas);
        if (!mesa.isActiva() || !mesa.getNegocio().isActivo()) {
            throw ComensalSinSesionException.mesaCerrada();
        }
        return new ComensalActual(
                comensal.getId(), sesion.getId(), mesa.getId(), mesa.getNumero(), NegocioResumenResponse.de(mesa.getNegocio()));
    }

    @Transactional(readOnly = true)
    public SesionComensalResponse vista(ComensalActual actual) {
        SesionMesa sesion = sesiones.findById(actual.idSesion()).orElseThrow(ComensalSinSesionException::yaNoEstas);
        return vista(actual, sesion);
    }

    private SesionComensalResponse vista(ComensalActual actual, SesionMesa sesion) {
        var enLaMesa = comensales.findByIdSesionOrderByOrdenAsc(sesion.getId()).stream()
                .filter(c -> !c.retirado())
                .toList();
        Comensal yo = enLaMesa.stream()
                .filter(c -> c.getId().equals(actual.idComensal()))
                .findFirst()
                .orElseThrow(ComensalSinSesionException::yaNoEstas);
        return new SesionComensalResponse(
                sesion.getId(),
                sesion.getEstado(),
                new SesionComensalResponse.MesaResumen(actual.idMesa(), actual.numeroMesa()),
                actual.negocio(),
                new SesionComensalResponse.Yo(yo.getId(), yo.getNombre(), yo.getOrden(), yo.confirmado()),
                enLaMesa.stream()
                        .map(c -> new SesionComensalResponse.Persona(c.getId(), c.getNombre(), c.getOrden()))
                        .toList(),
                wifi.tieneWifi(actual.idNegocio()));
    }

    /**
     * Con la fila de la mesa ya bloqueada: su sesión vigente, o null si no tiene. Si la que tenía estaba
     * abandonada, la cierra por inactividad (sus conexiones se cortan y sus llamados se descartan), para
     * que se pueda abrir otra. Lo usan el escaneo y "Abrir mesa" del mesero.
     */
    SesionMesa sesionVigenteBloqueada(Long idMesa, Instant ahora) {
        SesionMesa sesion = sesiones.findFirstByIdMesaAndEstadoNot(idMesa, EstadoSesion.CERRADA).orElse(null);
        if (sesion != null && abandonada(sesion, ahora)) {
            sesion.cerrarPorInactividad(ahora);
            llamados.descartarDeSesion(sesion.getId(), ahora);
            avisos.publishEvent(new AvisoTiempoReal.MesaTerminada(sesion.getIdNegocio(), sesion.getId()));
            // Antes de abrir la nueva: la base admite una sola sesión sin cerrar por mesa.
            sesiones.flush();
            return null;
        }
        return sesion;
    }

    /** La sesión no cerrada de la mesa, si no está abandonada. No cambia datos. */
    private Optional<SesionMesa> sesionVigente(Long idMesa, Instant ahora) {
        return sesiones.findFirstByIdMesaAndEstadoNot(idMesa, EstadoSesion.CERRADA)
                .filter(sesion -> !abandonada(sesion, ahora));
    }

    private boolean abandonada(SesionMesa sesion, Instant ahora) {
        return inactividad.abandonada(sesion, ahora);
    }

    /** Sin espacios de sobra; los espacios internos repetidos quedan en uno. Los errores le hablan al comensal. */
    static String limpiarNombre(String nombre) {
        return limpiarNombre(nombre, "Escribe tu nombre.", "Tu nombre puede tener hasta ");
    }

    /** Igual, para el nombre de otra persona que escribe el mesero ("Agregar persona"). */
    static String limpiarNombreDeOtro(String nombre) {
        return limpiarNombre(nombre, "Escribe el nombre.", "El nombre puede tener hasta ");
    }

    private static String limpiarNombre(String nombre, String siVacio, String siLargo) {
        String limpio = nombre == null ? "" : nombre.strip().replaceAll("\\s+", " ");
        if (limpio.isEmpty()) {
            throw new DatoInvalidoException("nombre", siVacio);
        }
        // El límite se mide ya limpio: "Ana" con espacios alrededor es un nombre válido.
        if (limpio.length() > Comensal.LONGITUD_MAXIMA_NOMBRE) {
            throw new DatoInvalidoException("nombre", siLargo + Comensal.LONGITUD_MAXIMA_NOMBRE + " caracteres.");
        }
        return conMayusculaInicial(limpio);
    }

    /**
     * Cada palabra escrita toda en minúscula pasa a empezar con mayúscula ("maría josé" → "María José",
     * "ana-maría" → "Ana-María"), respetando tildes y la ñ. Una palabra que ya trae alguna mayúscula
     * queda como está ("DJ", "McDonald"): fue a propósito.
     *
     * <p>Las partículas en medio del nombre (de, del, la, las, los, y, e) quedan en minúscula: "juan de
     * la cruz" → "Juan de la Cruz". La primera palabra siempre lleva mayúscula, aunque sea una
     * partícula: "de la torre" → "De la Torre".
     */
    static String conMayusculaInicial(String nombre) {
        StringBuilder resultado = new StringBuilder(nombre.length());
        String[] palabras = nombre.split(" ", -1);
        for (int i = 0; i < palabras.length; i++) {
            if (i > 0) {
                resultado.append(' ');
                if (PARTICULAS.contains(palabras[i])) {
                    resultado.append(palabras[i]);
                    continue;
                }
            }
            String[] partes = palabras[i].split("-", -1);
            for (int j = 0; j < partes.length; j++) {
                if (j > 0) {
                    resultado.append('-');
                }
                resultado.append(mayusculaInicialSiTodoEnMinuscula(partes[j]));
            }
        }
        return resultado.toString();
    }

    private static String mayusculaInicialSiTodoEnMinuscula(String parte) {
        if (parte.isEmpty() || !parte.equals(parte.toLowerCase(ESPANOL))) {
            return parte;
        }
        int primera = parte.codePointAt(0);
        return new String(Character.toChars(Character.toTitleCase(primera))) + parte.substring(Character.charCount(primera));
    }
}
