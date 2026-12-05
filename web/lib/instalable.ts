// La app instalable del personal: el manifest y cuándo invitar a instalarla (docs/diseno, "App instalable").
// Solo importa ./tokens.ts: se prueba con el ejecutor de pruebas de Node (lib/instalable.test.ts).
import { colores } from "./tokens.ts";

/**
 * La parte del sitio que es la app: el comensal (/m/...) nunca queda dentro. Sin barra al final: el alcance
 * se compara como prefijo, y "/personal/" dejaría fuera el inicio (/personal), que es el start_url.
 */
export const ALCANCE_APP = "/personal";
export const RUTA_MANIFEST = "/app.webmanifest";
export const RUTA_SERVICE_WORKER = "/sw.js";
/** La página que muestra el service worker cuando una pantalla del personal no carga por falta de red. */
export const RUTA_SIN_CONEXION = "/sin-conexion";

const GROUND_NOCHE = colores.find((c) => c.name === "ground")!.value.noche;

/** El manifest de la app del personal: empieza en /personal y no sale de ahí. */
export function manifest() {
  return {
    id: "/personal",
    name: "Parche",
    short_name: "Parche",
    description: "Mesas, llamados y cocina de tu negocio en Parche.",
    lang: "es-CO",
    start_url: "/personal",
    scope: ALCANCE_APP,
    // standalone y no fullscreen: iOS no soporta fullscreen, y el mesero necesita ver la hora y la batería.
    display: "standalone",
    theme_color: GROUND_NOCHE,
    background_color: GROUND_NOCHE,
    icons: [
      { src: "/iconos/icono-192.png", sizes: "192x192", type: "image/png", purpose: "any" },
      { src: "/iconos/icono-512.png", sizes: "512x512", type: "image/png", purpose: "any" },
      { src: "/iconos/icono-maskable-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
    ],
  };
}

export const COLOR_DEL_TEMA = GROUND_NOCHE;

/**
 * Lo que la tarjeta "Parche en tu celular" muestra:
 *  - "instalar": el navegador ofrece instalarla (Android, Chrome o Edge): botón "Instalar Parche".
 *  - "iphone": Safari no tiene botón para instalar: los pasos de "Agregar a inicio".
 *  - null: ya está instalada, la ocultó con "Ahora no" o el navegador no la puede instalar.
 */
export function invitacion(entorno: { instalada: boolean; oculta: boolean; hayAviso: boolean; ios: boolean }): "instalar" | "iphone" | null {
  if (entorno.instalada || entorno.oculta) return null;
  if (entorno.hayAviso) return "instalar";
  return entorno.ios ? "iphone" : null;
}

/** iPhone o iPad. El iPad con iPadOS se presenta como Mac, pero tiene pantalla táctil. */
export function esIos(agente: string, puntosTactiles: number): boolean {
  return /iPhone|iPad|iPod/.test(agente) || (/Macintosh/.test(agente) && puntosTactiles > 1);
}
