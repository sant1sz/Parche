// Notificaciones push del personal: qué muestra la tarjeta "Notificaciones" (docs/diseno, "Notificaciones").
// Solo lógica: se prueba con el ejecutor de pruebas de Node (lib/notificaciones.test.ts).
import type { Rol } from "./sesion.ts";

/**
 * - "oculta": el servidor no las tiene configuradas o el navegador no las soporta.
 * - "instalar-primero": iPhone en Safari; allí solo funcionan con la app instalada.
 * - "activar": se pueden activar con un toque.
 * - "bloqueadas": la persona las bloqueó; se explica dónde desbloquearlas.
 * - "activas": este dispositivo las recibe.
 */
export type EstadoNotificaciones = "oculta" | "instalar-primero" | "activar" | "bloqueadas" | "activas";

export function estadoNotificaciones(entorno: {
  /** La clave VAPID del servidor (null: no configurado). */
  clave: string | null;
  /** El navegador tiene service worker, PushManager y Notification. */
  soportado: boolean;
  ios: boolean;
  instalada: boolean;
  permiso: "default" | "granted" | "denied";
  /** Hay una suscripción con la clave actual del servidor. */
  suscrita: boolean;
}): EstadoNotificaciones {
  if (!entorno.clave) return "oculta";
  // En el iPhone, Safari no tiene PushManager en una pestaña: se ofrece instalar antes de mirar el soporte.
  if (entorno.ios && !entorno.instalada) return "instalar-primero";
  if (!entorno.soportado) return "oculta";
  if (entorno.permiso === "denied") return "bloqueadas";
  if (entorno.permiso === "granted" && entorno.suscrita) return "activas";
  return "activar";
}

/** Lo que le llega a cada rol, dicho en la tarjeta. */
export const QUE_LE_LLEGA: Record<Rol, string> = {
  MESERO: "Te avisamos los llamados, quién espera confirmación y los pagos por confirmar, aunque tengas el celular bloqueado.",
  COCINA: "Te avisamos cada pedido nuevo, aunque la pantalla esté apagada.",
  DUENO: "Recibes en este celular lo del mesero y lo de la cocina. Actívalas solo si las quieres.",
};

/** Dónde desbloquearlas. */
export function comoDesbloquear(ios: boolean): string {
  return ios
    ? "Actívalas en Ajustes > Notificaciones > Parche."
    : "Actívalas en los ajustes del sitio, en el candado junto a la dirección, o en Ajustes > Apps > Parche > Notificaciones.";
}

/** La clave VAPID (base64url) como la pide pushManager.subscribe (applicationServerKey). */
export function claveComoBytes(base64url: string): Uint8Array<ArrayBuffer> {
  const base64 = base64url.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - (base64url.length % 4)) % 4);
  const binario = atob(base64);
  const bytes = new Uint8Array(new ArrayBuffer(binario.length));
  for (let i = 0; i < binario.length; i++) bytes[i] = binario.charCodeAt(i);
  return bytes;
}

/** Si la suscripción se hizo con esta clave del servidor (si cambió, hay que suscribirse otra vez). */
export function mismaClave(deLaSuscripcion: ArrayBuffer | null | undefined, clave: string): boolean {
  if (!deLaSuscripcion) return false;
  const esperada = claveComoBytes(clave);
  const dada = new Uint8Array(deLaSuscripcion);
  return dada.length === esperada.length && dada.every((byte, i) => byte === esperada[i]);
}
