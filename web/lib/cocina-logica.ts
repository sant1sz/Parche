// Lógica de la pantalla de la cocina que no depende del navegador. Sin importaciones de valores:
// se prueba con node --test (lib/cocina-logica.test.ts).
import type { Cocina } from "./cocina.ts";

/** Cuánto espera un "Listo" o un "Entregado" antes de enviarse, mientras se ve "Deshacer". */
export const DESHACER_MS = 5000;

/** El estado se escribe siempre (docs/diseno, "Colores de estado"): nunca solo el color. */
export function textoDelEstado(estado: string, cancelado: boolean): string {
  if (cancelado) return "Cancelado";
  switch (estado) {
    case "RECIBIDO":
      return "Nuevo";
    case "EN_PREPARACION":
      return "Preparando";
    case "LISTO":
      return "Listo";
    case "ENTREGADO":
      return "Entregado";
    default:
      return "Cancelado";
  }
}

/** Ids de los pedidos nuevos (sin empezar y sin cancelar) que hay en la pantalla. */
export function idsNuevos(cocina: Cocina): number[] {
  return cocina.mesas.flatMap((m) => m.pedidos).filter((p) => p.estado === "RECIBIDO" && !p.cancelado).map((p) => p.id);
}

/**
 * Los pedidos nuevos que no estaban en la carga anterior: por ellos suena el aviso. En la primera carga
 * (`conocidos` null) no suena nada: esos pedidos ya estaban cuando se abrió la pantalla.
 */
export function llegaronNuevos(conocidos: ReadonlySet<number> | null, cocina: Cocina): number[] {
  if (conocidos === null) return [];
  return idsNuevos(cocina).filter((id) => !conocidos.has(id));
}

/** Título de la pestaña: cuántos pedidos esperan que alguien los empiece. */
export function tituloDeLaPestana(cocina: Cocina | null): string {
  const nuevos = cocina ? idsNuevos(cocina).length : 0;
  return nuevos > 0 ? `(${nuevos}) Cocina` : "Cocina";
}

/** Cuánto lleva un pedido, corto para leerse de lejos: "ahora", "6 min", "1 h 5 min". */
export function espera(desdeIso: string, ahora: number): string {
  const minutos = Math.max(0, Math.floor((ahora - new Date(desdeIso).getTime()) / 60_000));
  if (minutos < 1) return "ahora";
  if (minutos < 60) return `${minutos} min`;
  const horas = Math.floor(minutos / 60);
  const resto = minutos % 60;
  return resto === 0 ? `${horas} h` : `${horas} h ${resto} min`;
}

/**
 * Si un "Listo" o un "Entregado" que espera su cuenta regresiva todavía tiene sentido con lo que hay en
 * la pantalla: el pedido sigue ahí, no está cancelado y está en un estado desde el que esa acción vale.
 */
export function accionSigueValida(cocina: Cocina, idPedido: number, accion: "listo" | "entregado"): boolean {
  if (accion === "entregado") return cocina.listos.some((p) => p.id === idPedido && !p.cancelado);
  return cocina.mesas.some((m) =>
    m.pedidos.some((p) => p.id === idPedido && !p.cancelado && (p.estado === "RECIBIDO" || p.estado === "EN_PREPARACION")),
  );
}

/** Segundos que quedan para enviar un cambio con "Deshacer" (al menos 1 mientras no vence). */
export function segundosParaEnviar(vence: number, ahora: number): number {
  return Math.max(0, Math.ceil((vence - ahora) / 1000));
}
