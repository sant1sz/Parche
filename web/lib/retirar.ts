// Lo que el mesero lee antes de quitar a alguien de la mesa. Se prueba con node --test.
import { esMontoValido, formatearPesos } from "./formato.ts";

type ComensalAQuitar = {
  nombre: string;
  confirmado: boolean;
  /** Pueden faltar (un backend de otra versión) o venir mal: entonces el aviso no lleva monto. */
  totalPedido?: number | null;
  totalCarrito?: number | null;
};

/**
 * Aviso con lo que pasa con su dinero. Sin pedidos ni carrito, null: se pregunta como siempre.
 * - Pedidos de alguien confirmado: siguen en la cuenta (lo que se cocinó, se cobra).
 * - Pedidos de alguien sin confirmar: la cocina nunca los vio, y se cancelan.
 * - Carrito sin enviar: se descarta.
 * Si el monto de pedidos no es un número válido, el aviso es genérico, sin monto: nunca "$NaN".
 */
export function avisoAlQuitar({ nombre, confirmado, totalPedido, totalCarrito }: ComensalAQuitar): string | null {
  const conCarrito = esMontoValido(totalCarrito) && totalCarrito > 0;
  const carrito = formatearPesos(totalCarrito);
  const montoConocido = esMontoValido(totalPedido);
  if (montoConocido && totalPedido <= 0) {
    return conCarrito ? `${nombre} tiene ${carrito} en el carrito sin enviar. Se descarta: no llega a la cocina.` : null;
  }
  if (!montoConocido && conCarrito) {
    // Sin el monto de pedidos no se sabe si los tiene: se dice lo seguro (el carrito) y qué pasaría con ellos.
    const siTiene = confirmado ? "seguirán en la cuenta de la mesa" : "se cancelarán";
    return `${nombre} tiene ${carrito} en el carrito sin enviar. Se descarta: no llega a la cocina. Si tiene pedidos enviados, ${siTiene}.`;
  }
  const cuanto = montoConocido ? `${formatearPesos(totalPedido)} en pedidos` : "pedidos";
  const pedidos = confirmado
    ? `${nombre} tiene ${cuanto}. Seguirán en la cuenta de la mesa.`
    : `${nombre} tiene ${cuanto} sin confirmar. Se cancelarán: la cocina todavía no los ve.`;
  return conCarrito ? `${pedidos} Lo que tiene en el carrito sin enviar (${carrito}) se descarta.` : pedidos;
}
