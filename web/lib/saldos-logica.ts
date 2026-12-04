// Solo tipos importados: se prueba con el ejecutor de pruebas de Node (lib/saldos-logica.test.ts).
import type { CuentaMesa } from "./mesa.ts";
import type { Rol } from "./sesion.ts";

/** Lo que falta por cobrar de una mesa: lo sin pagar y lo que espera confirmación. */
export const faltaDe = (cuenta: Pick<CuentaMesa, "pendiente" | "porConfirmar">) => cuenta.pendiente + cuenta.porConfirmar;

/**
 * "Dar por perdido": solo el dueño, y solo lo que está sin pagar. Con pagos por confirmar, primero se
 * resuelven ("porConfirmar": se explica en vez de ofrecer el botón). null: no se muestra nada.
 */
export function darPorPerdidoPara(rol: Rol, cuenta: Pick<CuentaMesa, "pendiente" | "porConfirmar">): "ofrecer" | "porConfirmar" | null {
  if (rol !== "DUENO" || cuenta.pendiente <= 0) return null;
  return cuenta.porConfirmar > 0 ? "porConfirmar" : "ofrecer";
}
