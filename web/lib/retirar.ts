// Lo que el mesero lee antes de quitar a alguien de la mesa. Se prueba con node --test.
import { formatearPesos } from "./formato.ts";

type ComensalAQuitar = { nombre: string; confirmado: boolean; totalPedido: number; totalCarrito: number };

/**
 * Aviso con lo que pasa con su dinero. Sin pedidos ni carrito, null: se pregunta como siempre.
 * - Pedidos de alguien confirmado: siguen en la cuenta (lo que se cocinó, se cobra).
 * - Pedidos de alguien sin confirmar: la cocina nunca los vio, y se cancelan.
 * - Carrito sin enviar: se descarta.
 */
export function avisoAlQuitar({ nombre, confirmado, totalPedido, totalCarrito }: ComensalAQuitar): string | null {
  const carrito = formatearPesos(totalCarrito);
  if (totalPedido <= 0) {
    return totalCarrito > 0 ? `${nombre} tiene ${carrito} en el carrito sin enviar. Se descarta: no llega a la cocina.` : null;
  }
  const monto = formatearPesos(totalPedido);
  const pedidos = confirmado
    ? `${nombre} tiene ${monto} en pedidos. Seguirán en la cuenta de la mesa.`
    : `${nombre} tiene ${monto} en pedidos sin confirmar. Se cancelarán: la cocina todavía no los ve.`;
  return totalCarrito > 0 ? `${pedidos} Lo que tiene en el carrito sin enviar (${carrito}) se descarta.` : pedidos;
}
