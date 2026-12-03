import { pedirApi } from "@/lib/api";
import type { Tema } from "@/lib/tokens";

// Mesa, comensales y sesión. El token del comensal vive en una cookie httpOnly (parche_comensal):
// el navegador la envía solo y este código nunca la ve.

export type NegocioResumen = {
  id: number;
  nombre: string;
  barrio: string | null;
  ciudad: string;
  demo: boolean;
  tema: Tema;
};

export type EstadoSesion = "ABIERTA" | "CUENTA_PEDIDA" | "CERRADA";

export type Mesa = {
  id: number;
  numero: number;
  cuentaPedida: boolean;
  negocio: NegocioResumen;
};

export type SesionComensal = {
  idSesion: number;
  estado: EstadoSesion;
  mesa: { id: number; numero: number };
  negocio: NegocioResumen;
  yo: { id: number; nombre: string; orden: number; confirmado: boolean };
  comensales: { id: number; nombre: string; orden: number }[];
};

export type MesaPersonal = {
  idSesion: number;
  numeroMesa: number;
  estado: EstadoSesion;
  abiertaEn: string;
  ultimaActividadEn: string;
  revisar: boolean;
  porConfirmar: number;
  /** Pedidos que la cocina todavía no ve porque su comensal está sin confirmar. */
  pedidosPorConfirmar: number;
  comensales: ComensalMesa[];
  /** Pedidos que la cocina ve y todavía no se entregaron, en orden de llegada. */
  pedidos: PedidoEnCocina[];
};

/** Un pedido en la cocina, visto por el mesero (con quién lo pidió). */
export type PedidoEnCocina = {
  id: number;
  estado: "RECIBIDO" | "EN_PREPARACION" | "LISTO";
  comensal: string;
  lineas: { cantidad: number; producto: string; nota: string | null }[];
};

/** totalPedido: lo que ya pidió (enviado, sin cancelados); totalCarrito: lo que no ha enviado. En pesos. */
export type ComensalMesa = {
  id: number;
  nombre: string;
  orden: number;
  confirmado: boolean;
  totalPedido: number;
  totalCarrito: number;
};

// Cliente

export const obtenerMesa = (token: string) => pedirApi<Mesa>(`/mesas/${encodeURIComponent(token)}`);

export const unirseALaMesa = (token: string, nombre: string) =>
  pedirApi<SesionComensal>(`/mesas/${encodeURIComponent(token)}/comensales`, {
    method: "POST",
    body: JSON.stringify({ nombre }),
  });

export const miMesa = () => pedirApi<SesionComensal>("/comensal/yo");

export const salirDeLaMesa = () => pedirApi<void>("/comensal/salir", { method: "POST" });

// Personal

export const mesasAbiertas = () => pedirApi<MesaPersonal[]>("/personal/mesas");

export const confirmarComensales = (idSesion: number, comensales: number[]) =>
  pedirApi<MesaPersonal>(`/personal/sesiones/${idSesion}/confirmar`, {
    method: "POST",
    body: JSON.stringify({ comensales }),
  });

/** Con lo que el mesero vio en el aviso. Si cambió, responde 409 MONTO_DESACTUALIZADO y no quita a nadie. */
export const retirarComensal = (
  idSesion: number,
  idComensal: number,
  { totalPedido, totalCarrito, confirmado }: Pick<ComensalMesa, "totalPedido" | "totalCarrito" | "confirmado">,
) =>
  pedirApi<MesaPersonal>(`/personal/sesiones/${idSesion}/comensales/${idComensal}/retirar`, {
    method: "POST",
    body: JSON.stringify({ totalPedido, totalCarrito, confirmado }),
  });

/** El mesero llevó el pedido a la mesa. Responde la mesa actualizada. */
export const entregarPedido = (idPedido: number) =>
  pedirApi<MesaPersonal>(`/personal/pedidos/${idPedido}/entregado`, { method: "POST" });

/** Cancela un pedido que todavía no está listo; la cocina lo ve tachado hasta "Entendido". */
export const cancelarPedido = (idPedido: number) =>
  pedirApi<MesaPersonal>(`/personal/pedidos/${idPedido}/cancelar`, { method: "POST" });

export const cerrarMesa = (idSesion: number) =>
  pedirApi<void>(`/personal/sesiones/${idSesion}/cerrar`, { method: "POST" });

/** "hace 5 min", "hace 2 h 10 min". */
export function hace(fechaIso: string, ahora: number = Date.now()): string {
  const minutos = Math.max(0, Math.floor((ahora - new Date(fechaIso).getTime()) / 60_000));
  if (minutos < 1) return "hace un momento";
  if (minutos < 60) return `hace ${minutos} min`;
  const horas = Math.floor(minutos / 60);
  const resto = minutos % 60;
  return resto === 0 ? `hace ${horas} h` : `hace ${horas} h ${resto} min`;
}
