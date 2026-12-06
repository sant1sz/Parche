import { esIos, invitacion, sigueOculta, type Invitacion } from "./instalable.ts";

// Estado de la instalación de la app en este navegador, para la tarjeta "Parche en tu celular". Vive fuera
// de React porque el aviso de instalación (beforeinstallprompt) llega una sola vez y puede llegar antes de
// que se monte la tarjeta: se guarda aquí y la tarjeta lo lee con useSyncExternalStore.

/** El evento beforeinstallprompt de Chrome y Edge (no está en los tipos del DOM). */
type AvisoInstalacion = Event & {
  prompt(): Promise<void>;
  userChoice: Promise<{ outcome: "accepted" | "dismissed" }>;
};

const CLAVE_OCULTA = "parche.instalar.oculta";

/**
 * Dónde deja el aviso el script de app/personal/layout.tsx si llega antes de que React cargue: Chrome lo
 * manda una sola vez por página y, en un celular lento, puede llegar antes de la hidratación.
 */
export const AVISO_TEMPRANO = "__parcheAvisoInstalacion";

/** El script, en línea en el layout del personal: guarda el aviso y evita la barra automática de Chrome. */
export const SCRIPT_AVISO_TEMPRANO = `addEventListener("beforeinstallprompt",function(e){e.preventDefault();window.${AVISO_TEMPRANO}=e});`;

/** En el servidor no se invita: la tarjeta aparece solo cuando el navegador dice qué ofrecer. */
const EN_EL_SERVIDOR: Invitacion = { tarjeta: null, enlace: false };

let aviso: AvisoInstalacion | null = null;
let instalada = false;
let oculta = false;
let ios = false;
let estado: Invitacion = EN_EL_SERVIDOR;
let iniciado = false;
const oyentes = new Set<() => void>();

function recalcular() {
  estado = invitacion({ instalada, oculta, hayAviso: aviso !== null, ios });
  oyentes.forEach((oyente) => oyente());
}

/** Lee el navegador y empieza a escuchar el aviso de instalación. Se llama una vez, al cargar el personal. */
export function iniciarInstalacion() {
  if (iniciado || typeof window === "undefined") return;
  iniciado = true;
  instalada =
    window.matchMedia("(display-mode: standalone)").matches ||
    (navigator as Navigator & { standalone?: boolean }).standalone === true;
  ios = esIos(navigator.userAgent, navigator.maxTouchPoints);
  try {
    oculta = sigueOculta(localStorage.getItem(CLAVE_OCULTA), Date.now());
  } catch {
    // Sin almacenamiento (modo privado estricto): la tarjeta se puede volver a ver, no pasa nada.
  }
  const temprano = (window as unknown as Record<string, AvisoInstalacion | undefined>)[AVISO_TEMPRANO];
  if (temprano) aviso = temprano;
  window.addEventListener("beforeinstallprompt", (evento) => {
    // Sin preventDefault Chrome muestra su propia barra; Parche solo invita desde la tarjeta.
    evento.preventDefault();
    aviso = evento as AvisoInstalacion;
    recalcular();
  });
  window.addEventListener("appinstalled", () => {
    aviso = null;
    instalada = true;
    recalcular();
  });
  recalcular();
}

export function suscribirInstalacion(oyente: () => void) {
  oyentes.add(oyente);
  return () => {
    oyentes.delete(oyente);
  };
}

export const leerInstalacion = () => estado;
export const leerInstalacionEnServidor = () => EN_EL_SERVIDOR;

/**
 * "Instalar Parche": abre el diálogo del navegador. El aviso sirve una sola vez, se acepte o no: si la
 * persona cancela, cuenta como "Ahora no" (7 días). Si el navegador falla, la tarjeta se va hasta la
 * próxima vez que lo ofrezca.
 */
export async function instalar() {
  const actual = aviso;
  if (!actual) return;
  aviso = null;
  try {
    await actual.prompt();
    const { outcome } = await actual.userChoice;
    if (outcome === "accepted") instalada = true;
    else ocultarInvitacion();
  } catch {
    // El aviso ya se había usado o el navegador no lo dejó abrir: no hay nada más que hacer aquí.
  } finally {
    recalcular();
  }
}

/** "Ahora no": la oculta en este navegador por 7 días (queda el enlace "Instalar en el celular"). */
export function ocultarInvitacion() {
  oculta = true;
  try {
    localStorage.setItem(CLAVE_OCULTA, String(Date.now()));
  } catch {
    // Sin almacenamiento: se oculta hasta recargar.
  }
  recalcular();
}

/** "Instalar en el celular": vuelve a mostrar la tarjeta. */
export function mostrarInvitacion() {
  oculta = false;
  try {
    localStorage.removeItem(CLAVE_OCULTA);
  } catch {
    // Sin almacenamiento: no había nada guardado.
  }
  recalcular();
}

/** Si la app está instalada y si es un iPhone o iPad (para la tarjeta "Notificaciones"). */
export function dispositivo(): { instalada: boolean; ios: boolean } {
  iniciarInstalacion();
  return { instalada, ios };
}
