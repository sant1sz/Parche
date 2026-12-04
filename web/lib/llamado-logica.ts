// Llamar al mesero: lo que no depende del navegador. Sin importaciones de valores: se prueba con
// node --test (lib/llamado-logica.test.ts). Los tiempos son los del servidor (LlamadoService).
import type { LlamadoMesa, MiLlamado, MotivoLlamado } from "./llamado.ts";
import type { MesaPersonal } from "./mesa.ts";

/** Un llamado sin "Voy" se destaca ("Esperando 3 min") desde este tiempo. */
export const DESTACAR_DESDE_MS = 2 * 60_000;

export const NOMBRE_DEL_MOTIVO: Record<MotivoLlamado, string> = {
  PREGUNTA: "Una pregunta",
  CUBIERTOS: "Cubiertos o servilletas",
  OTRO: "Otro",
};

/** Lo que ve el mesero como motivo: el elegido, o "Llamado" si no eligió ninguno. */
export function motivoEscrito(motivo: MotivoLlamado | null): string {
  return motivo ? NOMBRE_DEL_MOTIVO[motivo] : "Llamado";
}

/** El estado en el pie del comensal. null si no hay llamado que mostrar. */
export function estadoDelLlamado(llamado: MiLlamado | null): string | null {
  switch (llamado?.estado) {
    case "PENDIENTE":
      return "Llamaste al mesero";
    case "EN_CAMINO":
      return "El mesero viene en camino";
    case "ATENDIDO":
      return "Atendido";
    default:
      return null;
  }
}

/** Si el llamado sigue sin resolver (la campana lleva un punto y no se llama otra vez). */
export function llamadoActivo(llamado: MiLlamado | null): boolean {
  return llamado?.estado === "PENDIENTE" || llamado?.estado === "EN_CAMINO";
}

/**
 * Si ya puede tocar "Recordar al mesero": nadie dijo "Voy" y pasaron 3 minutos desde el último aviso.
 * Cuenta desde {@link llegada}, la hora de este celular cuando llegó la mesa: el servidor manda segundos,
 * no una hora, para no depender del reloj del celular.
 */
export function puedeRecordar(llamado: MiLlamado | null, llegada: number, ahora: number): boolean {
  return (
    llamado?.estado === "PENDIENTE" &&
    llamado.segundosParaRecordar !== null &&
    ahora >= llegada + llamado.segundosParaRecordar * 1000
  );
}

/**
 * Segundos que faltan para poder llamar otra vez, contados desde que llegó la mesa (el servidor manda
 * segundos, no una hora: no depende del reloj del celular). Hacia arriba: con 0,4 s, todavía no.
 */
export function segundosRestantes(limite: number, ahora: number): number {
  return Math.max(0, Math.ceil((limite - ahora) / 1000));
}

/** La espera no es un error: se escribe en ink-muted, sin ícono de alerta. */
export function textoDeEspera(segundos: number): string {
  return `Podrás llamar de nuevo en ${segundos} s`;
}

export type LlamadoConMesa = LlamadoMesa & { numeroMesa: number; idSesion: number };

/** Los llamados de todas las mesas, del más antiguo al más nuevo. */
export function llamadosOrdenados(mesas: readonly MesaPersonal[]): LlamadoConMesa[] {
  return mesas
    .flatMap((m) => m.llamados.map((l) => ({ ...l, numeroMesa: m.numeroMesa, idSesion: m.idSesion })))
    .sort((a, b) => Date.parse(a.creadoEn) - Date.parse(b.creadoEn) || a.id - b.id);
}

/** Minutos que lleva esperando un llamado sin "Voy", si ya hay que destacarlo; null si no. */
export function minutosEsperando(llamado: LlamadoMesa, ahora: number): number | null {
  if (llamado.estado !== "PENDIENTE") return null;
  const transcurrido = ahora - Date.parse(llamado.creadoEn);
  return transcurrido >= DESTACAR_DESDE_MS ? Math.floor(transcurrido / 60_000) : null;
}

/** Título de la pestaña del mesero: cuántos llamados hay sin resolver. */
export function tituloDeMesas(llamados: number): string {
  return llamados > 0 ? `(${llamados}) Llamados · Mesas abiertas` : "Mesas abiertas";
}

/**
 * Lo que ya sonó: por cada llamado, su último aviso (el llamado o su último "Recordar"). Con la carga
 * anterior se sabe si hay que sonar otra vez.
 */
export function avisosDe(llamados: readonly LlamadoMesa[]): Map<number, string> {
  return new Map(llamados.map((l) => [l.id, l.recordadoEn ?? l.creadoEn]));
}

/** Cuántos avisos nuevos hay: llamados que no estaban, o que se recordaron. Al cargar por primera vez, ninguno. */
export function avisosNuevos(conocidos: ReadonlyMap<number, string> | null, llamados: readonly LlamadoMesa[]): number {
  if (conocidos === null) return 0;
  return llamados.filter((l) => conocidos.get(l.id) !== (l.recordadoEn ?? l.creadoEn)).length;
}

/** "Andrés Gómez" → "Andrés", para "Va Andrés". */
export function primerNombre(nombre: string): string {
  return nombre.trim().split(/\s+/)[0] ?? nombre;
}
