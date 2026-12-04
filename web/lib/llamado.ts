import { pedirApi } from "@/lib/api";
import type { MesaPersonal } from "@/lib/mesa";
import type { MesaComensal } from "@/lib/pedidos";

// Llamar al mesero: el comensal llama (con motivo opcional), el mesero responde "Voy" y "Atendido".
// Las reglas (un llamado activo por persona, límites, recordar) las aplica el servidor (LlamadoService).

export type MotivoLlamado = "PREGUNTA" | "CUBIERTOS" | "OTRO";
export type EstadoLlamado = "PENDIENTE" | "EN_CAMINO" | "ATENDIDO" | "CANCELADO" | "DESCARTADO";

/** El llamado de quien mira el menú: el activo, o el último atendido hace poco. */
export type MiLlamado = {
  estado: EstadoLlamado;
  motivo: MotivoLlamado | null;
  creadoEn: string;
  /** En cuántos segundos puede "Recordar al mesero", contados desde que llegó la mesa (0 si ya puede); null si ya alguien dijo "Voy". */
  segundosParaRecordar: number | null;
};

/** Un llamado sin resolver, visto por el mesero. */
export type LlamadoMesa = {
  id: number;
  idComensal: number;
  comensal: string;
  sinConfirmar: boolean;
  motivo: MotivoLlamado | null;
  estado: "PENDIENTE" | "EN_CAMINO";
  creadoEn: string;
  /** La última vez que tocó "Recordar al mesero": suena otra vez. */
  recordadoEn: string | null;
  /** Quién tocó "Voy". */
  enCaminoPor: string | null;
};

export const llamarAlMesero = (motivo: MotivoLlamado | null) =>
  pedirApi<MesaComensal>("/comensal/llamados", { method: "POST", body: JSON.stringify({ motivo }) });

/** "Ya no lo necesito". */
export const cancelarLlamado = () => pedirApi<MesaComensal>("/comensal/llamados/cancelar", { method: "POST" });

export const recordarLlamado = () => pedirApi<MesaComensal>("/comensal/llamados/recordar", { method: "POST" });

export const voyAlLlamado = (idLlamado: number) =>
  pedirApi<MesaPersonal>(`/personal/llamados/${idLlamado}/voy`, { method: "POST" });

export const llamadoAtendido = (idLlamado: number) =>
  pedirApi<MesaPersonal>(`/personal/llamados/${idLlamado}/atendido`, { method: "POST" });
