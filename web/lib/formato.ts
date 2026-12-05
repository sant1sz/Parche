const pesos = new Intl.NumberFormat("es-CO", { maximumFractionDigits: 0 });

/** Un monto que se puede mostrar: un número finito. Un campo que no llegó (undefined) o NaN no lo es. */
export function esMontoValido(valor: unknown): valor is number {
  return typeof valor === "number" && Number.isFinite(valor);
}

/**
 * Precio en pesos colombianos con punto de miles y sin decimales: 14000 → "$14.000". Si el monto no
 * llegó o no es un número (por ejemplo, un backend de otra versión), "—": nunca "$NaN".
 */
export function formatearPesos(valor: number | null | undefined): string {
  return esMontoValido(valor) ? `$${pesos.format(valor)}` : "—";
}

/** "hace 5 min", "hace 2 h 10 min". */
export function hace(fechaIso: string, ahora: number = Date.now()): string {
  const minutos = Math.max(0, Math.floor((ahora - new Date(fechaIso).getTime()) / 60_000));
  if (minutos < 1) return "hace un momento";
  if (minutos < 60) return `hace ${minutos} min`;
  const horas = Math.floor(minutos / 60);
  const resto = minutos % 60;
  return resto === 0 ? `hace ${horas} h` : `hace ${horas} h ${resto} min`;
}

// Fechas y horas en la hora de Colombia, la de los negocios, aunque el celular esté en otra zona.
const ZONA = "America/Bogota";
const HORA_MS = 60 * 60 * 1000;
const DIA_MS = 24 * HORA_MS;
const formatoHora = new Intl.DateTimeFormat("es-CO", { timeZone: ZONA, hour: "numeric", minute: "2-digit" });
const formatoDiaDeLaSemana = new Intl.DateTimeFormat("es-CO", { timeZone: ZONA, weekday: "long" });
const formatoFecha = new Intl.DateTimeFormat("es-CO", { timeZone: ZONA, day: "numeric", month: "long" });
const formatoFechaCorta = new Intl.DateTimeFormat("es-CO", { timeZone: ZONA, day: "numeric", month: "short" });
const formatoDiaCalendario = new Intl.DateTimeFormat("en-CA", { timeZone: ZONA }); // 2026-12-03

/** Cuántos días de calendario (en Colombia) hay entre dos momentos: 1 es ayer, aunque hayan pasado 2 h. */
function diasDeCalendario(desde: Date, hasta: Date): number {
  const dia = (fecha: Date) => Date.parse(formatoDiaCalendario.format(fecha));
  return Math.round((dia(hasta) - dia(desde)) / DIA_MS);
}

/** "a las 11:02 p. m.", "a la 1:05 p. m." */
function aLaHora(fecha: Date): string {
  const texto = formatoHora.format(fecha);
  return texto.startsWith("1:") ? `a la ${texto}` : `a las ${texto}`;
}

/**
 * Cuándo pasó algo, para leerlo días después:
 *  - en las últimas 24 h, "hace 2 h 10 min";
 *  - en la última semana, el día: "el jueves a las 11:02 p. m.";
 *  - antes, la fecha: "el 20 de noviembre a las 11:02 p. m.".
 */
export function cuandoFue(fechaIso: string, ahora: number = Date.now()): string {
  const fecha = new Date(fechaIso);
  if (ahora - fecha.getTime() < DIA_MS) return hace(fechaIso, ahora);
  const dias = diasDeCalendario(fecha, new Date(ahora));
  const dia = dias < 7 ? formatoDiaDeLaSemana.format(fecha) : formatoFecha.format(fecha);
  return `el ${dia} ${aLaHora(fecha)}`;
}

/** Lo mismo, corto, para una línea: "hace 40 min", "hace 2 h", "jueves", "20 nov". */
export function cuandoFueCorto(fechaIso: string, ahora: number = Date.now()): string {
  const fecha = new Date(fechaIso);
  const pasado = ahora - fecha.getTime();
  if (pasado < HORA_MS) return hace(fechaIso, ahora);
  if (pasado < DIA_MS) return `hace ${Math.floor(pasado / HORA_MS)} h`;
  if (diasDeCalendario(fecha, new Date(ahora)) < 7) return formatoDiaDeLaSemana.format(fecha);
  const partes = formatoFechaCorta.formatToParts(fecha);
  const parte = (tipo: string) => partes.find((p) => p.type === tipo)?.value ?? "";
  return `${parte("day")} ${parte("month").replace(/\.$/, "")}`;
}
