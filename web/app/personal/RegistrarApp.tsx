"use client";

import { useEffect } from "react";
import { ALCANCE_APP, RUTA_SERVICE_WORKER } from "@/lib/instalable";
import { iniciarInstalacion } from "@/lib/instalacion";

/**
 * Registra el service worker de la app del personal (public/sw.js) y empieza a escuchar el aviso de
 * instalación. No pinta nada.
 *
 * El service worker solo existe en producción: en desarrollo guardaría archivos que cambian a cada rato.
 */
export function RegistrarApp() {
  useEffect(() => {
    iniciarInstalacion();
    if (process.env.NODE_ENV !== "production" || !("serviceWorker" in navigator)) return;

    let registro: ServiceWorkerRegistration | undefined;
    navigator.serviceWorker
      // updateViaCache "none": el navegador pide sw.js siempre al servidor, así una versión nueva llega
      // en la siguiente visita y no días después.
      .register(RUTA_SERVICE_WORKER, { scope: ALCANCE_APP, updateViaCache: "none" })
      .then((r) => {
        registro = r;
        // Renueva la copia de "Sin conexión" y sus archivos, por si cambiaron con un despliegue.
        (r.active ?? r.waiting ?? r.installing)?.postMessage("renovar-sin-conexion");
      })
      .catch(() => {
        // Sin service worker la app funciona igual, solo sin la página "Sin conexión".
      });

    // Una app instalada puede quedarse abierta días: al volver a ella se busca una versión nueva.
    const alVolver = () => {
      if (document.visibilityState === "visible") registro?.update().catch(() => undefined);
    };
    document.addEventListener("visibilitychange", alVolver);
    return () => document.removeEventListener("visibilitychange", alVolver);
  }, []);

  return null;
}
