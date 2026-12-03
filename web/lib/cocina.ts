// La pantalla de la cocina: tipos y llamadas a la API (/api/cocina/*).
import { pedirApi } from "@/lib/api";
import type { EstadoPedido } from "@/lib/pedidos";

/** Una línea de un pedido enviado: cantidad, producto y nota. Sin precio. */
export type LineaPedido = { cantidad: number; producto: string; nota: string | null };

export type PedidoCocina = {
  id: number;
  idSesion: number;
  numeroMesa: number;
  estado: EstadoPedido;
  /** Cuándo lo vio la cocina por primera vez (al enviarlo o al confirmar a su comensal). */
  visibleDesde: string;
  listoEn: string | null;
  /** Lo canceló el mesero: queda tachado hasta "Entendido". */
  cancelado: boolean;
  lineas: LineaPedido[];
};

export type MesaCocina = { idSesion: number; numero: number; pedidos: PedidoCocina[] };

/** Por preparar, agrupado por mesa (la que espera hace más tiempo primero), y listos para llevar. */
export type Cocina = { mesas: MesaCocina[]; listos: PedidoCocina[] };

export type AccionCocina = "empezar" | "listo" | "entregado" | "cancelacion-vista";

export const pedidosDeLaCocina = () => pedirApi<Cocina>("/cocina/pedidos");

/** Responde la pantalla actualizada. 409 ESTADO_DESACTUALIZADO si el pedido ya cambió en otra pantalla. */
export const accionDeCocina = (idPedido: number, accion: AccionCocina) =>
  pedirApi<Cocina>(`/cocina/pedidos/${idPedido}/${accion}`, { method: "POST" });
