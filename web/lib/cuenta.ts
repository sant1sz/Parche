// La cuenta dividida: tipos y llamadas a la API (/api/comensal/cuenta, /api/comensal/pagos,
// /api/personal/pagos, /api/negocio/pagos).
import { pedirApi } from "@/lib/api";
import type { EstadoSesion, MesaPersonal } from "@/lib/mesa";

export type MetodoPago = "BREB" | "EFECTIVO" | "TARJETA";
export type EstadoPago = "AVISADO" | "CONFIRMADO";

export type LineaCuenta = { cantidad: number; producto: string; subtotal: number };

/** Quién cubrió una parte y si el mesero ya lo confirmó. */
export type Cobertura = { idPago: number; estado: EstadoPago; metodo: MetodoPago; idPagador: number; pagador: string };

export type ParteCuenta = {
  idComensal: number;
  nombre: string;
  orden: number;
  yo: boolean;
  retirado: boolean;
  consumo: number;
  lineas: LineaCuenta[];
  cobertura: Cobertura | null;
};

export type CuentaComensal = {
  estado: EstadoSesion;
  idYo: number;
  demo: boolean;
  partes: ParteCuenta[];
  totalMesa: number;
  pagado: number;
  porConfirmar: number;
  pendiente: number;
  /** null si el negocio no tiene llave ni QR de Bre-B. */
  breb: { llave: string | null; titular: string | null; tieneQr: boolean } | null;
};

export type SolicitudPago = { comensales: number[]; montoVisto: number; propina: number; metodo: MetodoPago };

export const cuentaDeLaMesa = () => pedirApi<CuentaComensal>("/comensal/cuenta");
export const pedirLaCuenta = () => pedirApi<CuentaComensal>("/comensal/cuenta/pedir", { method: "POST" });
/** 409 CUENTA_DESACTUALIZADA si la cuenta cambió; 409 PARTE_YA_PAGADA si alguien ya pagó una de esas partes. */
export const pagarPartes = (solicitud: SolicitudPago) =>
  pedirApi<CuentaComensal>("/comensal/pagos", { method: "POST", body: JSON.stringify(solicitud) });
/** La imagen del QR de Bre-B del negocio de la mesa. */
export const RUTA_QR_COMENSAL = "/api/comensal/cuenta/qr";

// Mesero
export const confirmarPago = (idPago: number) => pedirApi<MesaPersonal>(`/personal/pagos/${idPago}/confirmar`, { method: "POST" });
export const rechazarPago = (idPago: number) => pedirApi<MesaPersonal>(`/personal/pagos/${idPago}/rechazar`, { method: "POST" });
export const registrarPago = (idSesion: number, solicitud: SolicitudPago) =>
  pedirApi<MesaPersonal>(`/personal/sesiones/${idSesion}/pagos`, { method: "POST", body: JSON.stringify(solicitud) });
export const reabrirCuenta = (idSesion: number) =>
  pedirApi<MesaPersonal>(`/personal/sesiones/${idSesion}/reabrir`, { method: "POST" });

// Dueño
export type PagosNegocio = { llave: string | null; titular: string | null; tieneQr: boolean; qrActualizadoEn: string | null; demo: boolean };
export const pagosDelNegocio = () => pedirApi<PagosNegocio>("/negocio/pagos");
export const guardarBreb = (llave: string, titular: string) =>
  pedirApi<PagosNegocio>("/negocio/pagos", { method: "PUT", body: JSON.stringify({ llave, titular }) });
export function subirQr(archivo: File) {
  const datos = new FormData();
  datos.append("archivo", archivo);
  return pedirApi<PagosNegocio>("/negocio/pagos/qr", { method: "PUT", body: datos });
}
export const borrarQr = () => pedirApi<PagosNegocio>("/negocio/pagos/qr", { method: "DELETE" });
export const RUTA_QR_NEGOCIO = "/api/negocio/pagos/qr";
