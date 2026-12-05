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
 * Lo que el inicio del personal muestra para invitar a instalar la app:
 *  - tarjeta "instalar": el navegador ofrece instalarla (Android, Chrome o Edge): botón "Instalar Parche".
 *  - tarjeta "iphone": Safari no tiene botón para instalar: los pasos de "Agregar a inicio".
 *  - enlace: la tarjeta se ocultó con "Ahora no", pero se puede instalar: "Instalar en el celular" la
 *    vuelve a mostrar.
 * Ya instalada, o en un navegador que no la puede instalar, nada.
 */
export type Invitacion = { tarjeta: "instalar" | "iphone" | null; enlace: boolean };

export function invitacion(entorno: { instalada: boolean; oculta: boolean; hayAviso: boolean; ios: boolean }): Invitacion {
  const forma = entorno.instalada ? null : entorno.hayAviso ? "instalar" : entorno.ios ? "iphone" : null;
  if (!forma) return { tarjeta: null, enlace: false };
  return entorno.oculta ? { tarjeta: null, enlace: true } : { tarjeta: forma, enlace: false };
}

/** "Ahora no" oculta la tarjeta por 7 días; después vuelve a aparecer. */
export const DIAS_OCULTA = 7;

/**
 * Si la tarjeta sigue oculta, según lo guardado al tocar "Ahora no" (la hora, en milisegundos). Un valor
 * que no es una hora, o una hora en el futuro (el reloj del celular cambió), no la oculta.
 */
export function sigueOculta(guardada: string | null, ahora: number): boolean {
  if (guardada === null) return false;
  const pasado = ahora - Number(guardada);
  return Number.isFinite(pasado) && pasado >= 0 && pasado < DIAS_OCULTA * 24 * 60 * 60 * 1000;
}

/** iPhone o iPad. El iPad con iPadOS se presenta como Mac, pero tiene pantalla táctil. */
export function esIos(agente: string, puntosTactiles: number): boolean {
  return /iPhone|iPad|iPod/.test(agente) || (/Macintosh/.test(agente) && puntosTactiles > 1);
}
