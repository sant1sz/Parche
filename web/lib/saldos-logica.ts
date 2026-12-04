// Solo tipos importados: se prueba con el ejecutor de pruebas de Node (lib/saldos-logica.test.ts).
import type { CuentaMesa, PendientesDeCierre } from "./mesa.ts";
import type { Rol } from "./sesion.ts";

/** Lo que falta por cobrar de una mesa: lo sin pagar y lo que espera confirmación. */
export const faltaDe = (cuenta: Pick<CuentaMesa, "pendiente" | "porConfirmar">) => cuenta.pendiente + cuenta.porConfirmar;

/**
 * Si lo pendiente sigue siendo lo que el mesero vio (sin importar el orden): "Es un grupo nuevo" solo cierra
 * a la fuerza lo que vio. Si cambió (volvieron a pedir, llegó un pago), primero lo vuelve a ver.
 */
export function mismosPendientes(vistos: PendientesDeCierre, ahora: PendientesDeCierre): boolean {
  const clave = (p: PendientesDeCierre) =>
    JSON.stringify([p.sinPagar.map((s) => `${s.nombre}:${s.monto}`).sort(), p.pagosPorConfirmar, p.pedidosSinEntregar]);
  return clave(vistos) === clave(ahora);
}

/**
 * "Dar por perdido": solo el dueño, y solo lo que está sin pagar. Con pagos por confirmar, primero se
 * resuelven ("porConfirmar": se explica en vez de ofrecer el botón). null: no se muestra nada.
 */
export function darPorPerdidoPara(rol: Rol, cuenta: Pick<CuentaMesa, "pendiente" | "porConfirmar">): "ofrecer" | "porConfirmar" | null {
  if (rol !== "DUENO" || cuenta.pendiente <= 0) return null;
  return cuenta.porConfirmar > 0 ? "porConfirmar" : "ofrecer";
}
