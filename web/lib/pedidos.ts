import { pedirApi } from "@/lib/api";
import type { MiLlamado } from "@/lib/llamado";
import type { EstadoSesion } from "@/lib/mesa";

// Menú, carrito y pedidos del comensal. La cookie parche_comensal identifica a la persona.

export type ProductoMenu = {
  id: number;
  nombre: string;
  descripcion: string | null;
  precio: number;
  disponible: boolean;
};

export type MenuComensal = {
  categorias: { id: number; nombre: string; productos: ProductoMenu[] }[];
};

export type EstadoPedido = "RECIBIDO" | "EN_PREPARACION" | "LISTO" | "ENTREGADO" | "CANCELADO";

export type ItemMesa = {
  id: number;
  idProducto: number;
  nombre: string;
  precioUnitario: number;
  cantidad: number;
  nota: string | null;
  subtotal: number;
  /** En el carrito: si el producto se agotó después de elegirlo. */
  disponible: boolean;
};

export type PedidoEnviado = {
  id: number;
  estado: EstadoPedido;
  /** La cocina todavía no lo ve: espera a que el mesero confirme a quien lo pidió. */
  enEspera: boolean;
  creadoEn: string;
  items: ItemMesa[];
  total: number;
  /** El nombre del mesero que lo pidió por la persona; null si lo pidió ella. */
  pedidoPor: string | null;
};

export type PersonaMesa = {
  id: number;
  nombre: string;
  orden: number;
  confirmado: boolean;
  /** El mesero la quitó de la mesa. Aparece solo si pidió algo que no se canceló: eso se cobra. */
  retirado: boolean;
  /** La agregó el mesero: no tiene celular en Parche. */
  sinCelular: boolean;
  carrito: ItemMesa[];
  pedidos: PedidoEnviado[];
  totalCarrito: number;
  totalPedido: number;
};

export type MesaComensal = {
  idSesion: number;
  estado: EstadoSesion;
  idYo: number;
  yoConfirmado: boolean;
  personas: PersonaMesa[];
  totalMesa: number;
  /** Si un pago ya cubre la propia parte (avisado o confirmado por el mesero). */
  miParte: "SIN_PAGAR" | "POR_CONFIRMAR" | "PAGADO";
  /** Su llamado al mesero activo, o el último atendido hace poco; null si no hay. */
  miLlamado: MiLlamado | null;
  /** Cuántos segundos faltan para poder llamar otra vez (solo después de cancelar); 0 si ya puede. */
  segundosParaLlamar: number;
};

export const menuComensal = () => pedirApi<MenuComensal>("/comensal/menu");

export const mesaComensal = () => pedirApi<MesaComensal>("/comensal/mesa");

export const agregarAlCarrito = (idProducto: number, cantidad: number, nota: string | null) =>
  pedirApi<MesaComensal>("/comensal/carrito", {
    method: "POST",
    body: JSON.stringify({ idProducto, cantidad, nota }),
  });

export const cambiarItem = (idItem: number, cantidad: number, nota: string | null) =>
  pedirApi<MesaComensal>(`/comensal/carrito/${idItem}`, {
    method: "PATCH",
    body: JSON.stringify({ cantidad, nota }),
  });

export const quitarItem = (idItem: number) =>
  pedirApi<MesaComensal>(`/comensal/carrito/${idItem}`, { method: "DELETE" });

export const pedir = () => pedirApi<MesaComensal>("/comensal/pedidos", { method: "POST" });

/** Cómo se le dice al cliente en qué va su pedido. */
export function estadoDelPedido(pedido: PedidoEnviado): string {
  if (pedido.enEspera) return "Esperando al mesero";
  switch (pedido.estado) {
    case "RECIBIDO":
      return "Recibido en la cocina";
    case "EN_PREPARACION":
      return "En preparación";
    case "LISTO":
      return "Listo";
    case "ENTREGADO":
      return "Entregado";
    case "CANCELADO":
      return "Cancelado";
  }
}
