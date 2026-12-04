// El Wi-Fi para los clientes: /api/negocio/wifi (el dueño), /api/personal/wifi y /api/comensal/wifi.
// La clave llega solo en estas respuestas (sin caché) y nunca se guarda en el navegador.
import { pedirApi } from "@/lib/api";

/** Para compartir: la red, la clave (null: red abierta) y los módulos del QR ("1" oscuro, "0" claro). */
export type Wifi = { red: string; clave: string | null; qr: string[] };

/** Lo que ve el dueño. red null: no lo ha configurado. */
export type WifiNegocio = { red: string | null; clave: string | null; demo: boolean };

export const wifiDelNegocio = () => pedirApi<WifiNegocio>("/negocio/wifi");
/** Clave vacía: una red abierta. */
export const guardarWifi = (red: string, clave: string) =>
  pedirApi<WifiNegocio>("/negocio/wifi", { method: "PUT", body: JSON.stringify({ red, clave }) });
export const quitarWifi = () => pedirApi<WifiNegocio>("/negocio/wifi", { method: "DELETE" });

/** 404 si el negocio no tiene Wi-Fi para clientes. */
export const wifiParaPersonal = () => pedirApi<Wifi>("/personal/wifi");
/** 409 SIN_CONFIRMAR si el mesero todavía no confirmó a la persona; 404 si el negocio no tiene. */
export const wifiParaComensal = () => pedirApi<Wifi>("/comensal/wifi");
