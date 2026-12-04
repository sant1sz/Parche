// Saldos pendientes: mesas cerradas con plata por cobrar (/api/personal/saldos). Se cobran con los mismos
// endpoints de la cuenta (lib/cuenta.ts), que responden la mesa aunque esté cerrada.
import { pedirApi } from "@/lib/api";
import type { CuentaMesa } from "@/lib/mesa";

export type SaldoPendiente = { idSesion: number; numeroMesa: number; abiertaEn: string; cerradaEn: string; cuenta: CuentaMesa };

/** Los de los últimos 30 días, del cierre más reciente al más antiguo. */
export const saldosPendientes = () => pedirApi<SaldoPendiente[]>("/personal/saldos");

/** Solo el dueño (403 para el mesero). Con el monto que vio: si cambió, 409 CUENTA_DESACTUALIZADA. */
export const darPorPerdido = (idSesion: number, montoVisto: number) =>
  pedirApi<void>(`/personal/sesiones/${idSesion}/saldo/perdido`, { method: "POST", body: JSON.stringify({ montoVisto }) });
