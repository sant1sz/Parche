"use client";

import { useEffect, useRef, useState } from "react";
import { ConexionEnVivo, type Comprobacion, type Entorno, type EstadoEnVivo } from "@/lib/en-vivo";

/** El navegador de verdad para ConexionEnVivo (lib/en-vivo.ts). */
const navegador: Entorno = {
  // Mismo origen: la cookie de sesión viaja sola por el rewrite /api/* de Next.
  crearFuente: (url) => new EventSource(url),
  programar: (accion, ms) => window.setTimeout(accion, ms),
  cancelar: (id) => window.clearTimeout(id),
  visible: () => document.visibilityState === "visible",
  escuchar: (manejador) => {
    const visibilidad = () => manejador(document.visibilityState === "visible" ? "visible" : "oculta");
    const historial = (evento: PageTransitionEvent) => {
      if (evento.persisted) manejador("restaurada");
    };
    const enLinea = () => manejador("en-linea");
    document.addEventListener("visibilitychange", visibilidad);
    window.addEventListener("pageshow", historial);
    window.addEventListener("online", enLinea);
    return () => {
      document.removeEventListener("visibilitychange", visibilidad);
      window.removeEventListener("pageshow", historial);
      window.removeEventListener("online", enLinea);
    };
  },
  aleatorio: Math.random,
};

type Opciones = {
  /** Eventos que significan "algo cambió". */
  eventos: string[];
  /** Recargar lo que cambió (avisos seguidos se juntan). */
  alCambio: () => void;
  /** Recargar todo: se abrió o se reabrió la conexión. */
  alConectar: () => void;
  /** Consultar el estado con el GET normal tras un error: "terminar" si la sesión terminó. */
  comprobar: () => Promise<Comprobacion>;
};

/**
 * Mantiene abierta la conexión de tiempo real mientras el componente esté montado y devuelve su
 * estado, para que la pantalla ajuste su actualización periódica (más lenta en vivo, normal si no).
 */
export function useEnVivo(url: string, opciones: Opciones): EstadoEnVivo {
  const [estado, setEstado] = useState<EstadoEnVivo>("conectando");
  // Las funciones cambian en cada render; la conexión usa siempre las últimas sin reabrirse.
  const actuales = useRef(opciones);
  useEffect(() => {
    actuales.current = opciones;
  });

  useEffect(() => {
    const conexion = new ConexionEnVivo(
      {
        url,
        eventos: actuales.current.eventos,
        alCambio: () => actuales.current.alCambio(),
        alConectar: () => actuales.current.alConectar(),
        comprobar: () => actuales.current.comprobar(),
        alEstado: setEstado,
      },
      navegador,
    );
    conexion.iniciar();
    return () => conexion.detener();
  }, [url]);

  return estado;
}
