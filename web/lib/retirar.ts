// Lo que el mesero lee antes de quitar a alguien de la mesa. Se prueba con node --test.
import { formatearPesos } from "./formato.ts";

type ComensalAQuitar = { nombre: string; confirmado: boolean; totalPedido: number };

/**
 * Aviso con el monto de lo que ya pidió. Sin pedidos, null: se pregunta como siempre.
 * - Confirmado: sus pedidos siguen en la cuenta (lo que se cocinó, se cobra).
 * - Sin confirmar: la cocina nunca los vio, y se cancelan.
 */
export function avisoAlQuitar({ nombre, confirmado, totalPedido }: ComensalAQuitar): string | null {
  if (totalPedido <= 0) return null;
  const monto = formatearPesos(totalPedido);
  return confirmado
    ? `${nombre} tiene ${monto} en pedidos. Seguirán en la cuenta de la mesa.`
    : `${nombre} tiene ${monto} en pedidos sin confirmar. Se cancelarán: la cocina todavía no los ve.`;
}
