import { pedirApi } from "@/lib/api";
import type { LlamadoMesa } from "@/lib/llamado";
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
  /** El negocio tiene Wi-Fi para clientes (sin la red ni la clave: esas llegan con lib/wifi.ts). */
  hayWifi: boolean;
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
  cuenta: CuentaMesa;
  /** Llamados al mesero sin resolver, del más antiguo al más nuevo. */
  llamados: LlamadoMesa[];
};

/** La cuenta de la mesa vista por el mesero (lib/cuenta.ts tiene la del comensal). Montos en pesos. */
export type CuentaMesa = {
  total: number;
  pagado: number;
  porConfirmar: number;
  pendiente: number;
  /** Todo lo consumido está cubierto por pagos confirmados. */
  pagada: boolean;
  partes: { idComensal: number; nombre: string; retirado: boolean; consumo: number; estado: "SIN_PAGAR" | "POR_CONFIRMAR" | "PAGADO" }[];
  pagos: {
    id: number;
    estado: "AVISADO" | "CONFIRMADO";
    metodo: "BREB" | "EFECTIVO" | "TARJETA";
    pagador: string;
    cubre: string[];
    monto: number;
    propina: number;
    avisadoEn: string | null;
  }[];
  rechazados: { pagador: string; cubria: string[]; monto: number; metodo: "BREB" | "EFECTIVO" | "TARJETA"; rechazadoEn: string }[];
};

/** Lo que el servidor devuelve al cerrar una mesa con pendientes (409 CIERRE_CON_PENDIENTES). */
export type PendientesDeCierre = { sinPagar: { nombre: string; monto: number }[]; pagosPorConfirmar: number; pedidosSinEntregar: number };

/**
 * Al confirmar (o abrir) una mesa con más de 2 horas sin actividad y algo pendiente, puede que sea de un
 * grupo que ya se fue (409 PENDIENTES_DE_ANTES). idSesion: la sesión anterior, para cerrarla.
 */
export type PendientesDeAntes = PendientesDeCierre & { idSesion: number };

/** Un pedido en la cocina, visto por el mesero (con quién lo pidió). */
export type PedidoEnCocina = {
  id: number;
  estado: "RECIBIDO" | "EN_PREPARACION" | "LISTO";
  idComensal: number;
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
  /** La agregó el mesero: no tiene celular en Parche y el mesero pide por ella. */
  sinCelular: boolean;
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

/**
 * En una mesa para revisar con pendientes responde 409 PENDIENTES_DE_ANTES; con revisado ("Es el mismo
 * grupo"), confirma igual.
 */
export const confirmarComensales = (idSesion: number, comensales: number[], revisado = false) =>
  pedirApi<MesaPersonal>(`/personal/sesiones/${idSesion}/confirmar`, {
    method: "POST",
    body: JSON.stringify({ comensales, revisado }),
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

/** Con pendientes (consumo sin pagar, pagos por confirmar, pedidos sin entregar) responde 409, salvo con forzar. */
export const cerrarMesa = (idSesion: number, forzar = false) =>
  pedirApi<void>(`/personal/sesiones/${idSesion}/cerrar`, {
    method: "POST",
    ...(forzar ? { body: JSON.stringify({ forzar: true }) } : {}),
  });

/** "hace 5 min", "hace 2 h 10 min". */
export function hace(fechaIso: string, ahora: number = Date.now()): string {
  const minutos = Math.max(0, Math.floor((ahora - new Date(fechaIso).getTime()) / 60_000));
  if (minutos < 1) return "hace un momento";
  if (minutos < 60) return `hace ${minutos} min`;
  const horas = Math.floor(minutos / 60);
  const resto = minutos % 60;
  return resto === 0 ? `hace ${horas} h` : `hace ${horas} h ${resto} min`;
}
