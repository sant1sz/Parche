// Notificaciones push en este dispositivo: la suscripción del navegador y la API (/api/personal/push).
// El service worker (public/sw.js) las muestra y abre la pantalla al tocarlas.
import { pedirApi } from "@/lib/api";
import { ALCANCE_APP } from "@/lib/instalable";
import { claveComoBytes, mismaClave } from "@/lib/notificaciones";

export const obtenerClavePush = () => pedirApi<{ clavePublica: string | null }>("/personal/push/clave");

const guardarSuscripcion = (suscripcion: PushSubscription) =>
  pedirApi<void>("/personal/push", { method: "PUT", body: JSON.stringify(suscripcion.toJSON()) });

const borrarSuscripcion = (endpoint: string) =>
  pedirApi<void>("/personal/push", { method: "DELETE", body: JSON.stringify({ endpoint }) });

export const probarNotificacion = (endpoint: string) =>
  pedirApi<void>("/personal/push/prueba", { method: "POST", body: JSON.stringify({ endpoint }) });

/** El navegador puede recibir push: service worker, PushManager y Notification. */
export function pushSoportado(): boolean {
  return typeof window !== "undefined" && "serviceWorker" in navigator && "PushManager" in window && "Notification" in window;
}

/**
 * El registro del service worker de la app. Solo existe en producción (RegistrarApp): en desarrollo, o
 * si no se pudo registrar, no hay push. Se espera un momento porque el registro corre al cargar.
 */
export async function registroDeLaApp(): Promise<ServiceWorkerRegistration | null> {
  if (!pushSoportado()) return null;
  for (let intento = 0; intento < 20; intento++) {
    const registro = await navigator.serviceWorker.getRegistration(ALCANCE_APP);
    if (registro?.active) return registro;
    await new Promise((listo) => setTimeout(listo, 250));
  }
  return null;
}

/**
 * La suscripción de este dispositivo si sigue sirviendo: hecha con la clave actual del servidor. Si se
 * hizo con otra (las claves cambiaron), se cancela: hay que activarlas otra vez.
 */
export async function suscripcionVigente(registro: ServiceWorkerRegistration, clave: string): Promise<PushSubscription | null> {
  const suscripcion = await registro.pushManager.getSubscription();
  if (!suscripcion) return null;
  if (mismaClave(suscripcion.options.applicationServerKey, clave)) return suscripcion;
  await suscripcion.unsubscribe().catch(() => undefined);
  return null;
}

/** Le recuerda al servidor que este dispositivo sigue (cada vez que se abre la app; vencen a los 30 días). */
export async function renovar(suscripcion: PushSubscription) {
  await guardarSuscripcion(suscripcion);
}

/**
 * "Activar notificaciones". Se llama directo desde el toque: el iPhone solo pide el permiso así. Si el
 * servidor no la acepta, se cancela la suscripción del navegador para no dejarla a medias.
 */
export async function activar(registro: ServiceWorkerRegistration, clave: string): Promise<PushSubscription | null> {
  const permiso = await Notification.requestPermission();
  if (permiso !== "granted") return null;
  const suscripcion = await registro.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: claveComoBytes(clave) });
  try {
    await guardarSuscripcion(suscripcion);
  } catch (error) {
    await suscripcion.unsubscribe().catch(() => undefined);
    throw error;
  }
  return suscripcion;
}

/** "Desactivar" (y al salir): el servidor la olvida y el navegador la cancela. */
export async function desactivar(suscripcion: PushSubscription) {
  await borrarSuscripcion(suscripcion.endpoint).catch(() => undefined);
  await suscripcion.unsubscribe().catch(() => undefined);
}

/**
 * Al salir de la app: desactiva las de este dispositivo, si las hay, para que no le sigan llegando los
 * avisos de quien salió. No falla ni demora la salida más de un momento.
 */
export async function desactivarAlSalir() {
  if (!pushSoportado()) return;
  try {
    const registro = await navigator.serviceWorker.getRegistration(ALCANCE_APP);
    const suscripcion = await registro?.pushManager.getSubscription();
    // Con la red lenta no se queda esperando: salir no puede tardar más de 3 segundos.
    if (suscripcion) await Promise.race([desactivar(suscripcion), new Promise((listo) => setTimeout(listo, 3000))]);
  } catch {
    // Sin service worker o sin red: el servidor la borra cuando el servicio de push diga que ya no existe.
  }
}
