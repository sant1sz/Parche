// La cuenta: lo que no depende del navegador. Sin importaciones de valores: se prueba con node --test
// (lib/cuenta-logica.test.ts). Las reglas de montos son las mismas del backend (CuentaService).
import type { CuentaComensal, MetodoPago, ParteCuenta } from "./cuenta.ts";
import type { MesaPersonal, PendientesDeCierre } from "./mesa.ts";

/** Propina sugerida: el 10 %, redondeado a $100. */
export function propinaSugerida(monto: number): number {
  return Math.round((monto * 0.1) / 100) * 100;
}

/** Tope de la propina: el 30 % del monto o $10.000, lo que sea mayor (CuentaService.propinaMaxima). */
export function propinaMaxima(monto: number): number {
  return Math.max(Math.floor((monto * 30) / 100), 10_000);
}

/** Las partes que se pueden pagar: con consumo y que nadie ha cubierto. */
export function partesPendientes(cuenta: CuentaComensal): ParteCuenta[] {
  return cuenta.partes.filter((p) => p.consumo > 0 && p.cobertura === null);
}

/**
 * Las partes elegidas que siguen pendientes. La cuenta se actualiza mientras se paga: si otra persona
 * pagó una de las elegidas, sale de la suma y de lo que se envía.
 */
export function elegidasPendientes(cuenta: CuentaComensal, elegidas: ReadonlySet<number>): number[] {
  return partesPendientes(cuenta).filter((p) => elegidas.has(p.idComensal)).map((p) => p.idComensal);
}

/** Lo que suman las partes elegidas que siguen pendientes. */
export function montoDe(cuenta: CuentaComensal, elegidas: ReadonlySet<number>): number {
  const vigentes = new Set(elegidasPendientes(cuenta, elegidas));
  return cuenta.partes.filter((p) => vigentes.has(p.idComensal)).reduce((suma, p) => suma + p.consumo, 0);
}

/**
 * Lo que dice cada parte de la mesa. "Pagado" o "Pago por confirmar", con quién pagó si no fue la
 * misma persona; "Sin pagar"; o "Sin consumo".
 */
export function estadoDeParte(parte: ParteCuenta): string {
  if (parte.consumo === 0 && parte.cobertura === null) return "Sin consumo";
  if (parte.cobertura === null) return "Sin pagar";
  const quien = parte.cobertura.idPagador === parte.idComensal ? "" : `, pagó ${parte.cobertura.pagador}`;
  return (parte.cobertura.estado === "CONFIRMADO" ? "Pagado" : "Pago por confirmar") + quien;
}

/**
 * El aviso de la propia parte, arriba de la cuenta: "Beto pagó tu parte.", "Pagaste tu parte." o el
 * pago que espera al mesero. null si la parte está sin pagar.
 */
export function avisoDeMiParte(cuenta: CuentaComensal): string | null {
  const yo = cuenta.partes.find((p) => p.yo);
  if (!yo?.cobertura) return null;
  const porConfirmar = yo.cobertura.estado === "AVISADO" ? " Falta que el mesero lo confirme." : "";
  if (yo.cobertura.idPagador === yo.idComensal) {
    return yo.cobertura.estado === "AVISADO" ? "Avisaste que pagaste tu parte. Falta que el mesero lo confirme." : "Pagaste tu parte.";
  }
  return `${yo.cobertura.pagador} pagó tu parte.${porConfirmar}`;
}

export const NOMBRE_DEL_METODO: Record<MetodoPago, string> = {
  BREB: "Bre-B",
  EFECTIVO: "efectivo",
  TARJETA: "datáfono",
};

/** Lo que escribe la persona en "Otro valor": pesos enteros, sin puntos ni signo. null si no es válido. */
export function leerPesos(texto: string): number | null {
  const limpio = texto.replace(/[.\s$]/g, "");
  if (!/^\d{1,9}$/.test(limpio)) return null;
  return Number(limpio);
}

/** "$1.800" sin importar formato.ts (estas funciones se prueban sin el resto de la web). */
function pesos(valor: number): string {
  return "$" + new Intl.NumberFormat("es-CO", { maximumFractionDigits: 0 }).format(valor);
}

/** Lo que recibió el mesero, con la propina aparte: "$27.500, incluye $2.500 de propina". */
export function totalConPropina(monto: number, propina: number): string {
  return propina > 0 ? `${pesos(monto + propina)}, incluye ${pesos(propina)} de propina` : pesos(monto);
}

/** Propinas de la mesa: las de pagos confirmados y las que esperan confirmación. */
export function propinasDeLaMesa(mesa: Pick<MesaPersonal, "cuenta">): { confirmadas: number; porConfirmar: number } {
  let confirmadas = 0;
  let porConfirmar = 0;
  for (const p of mesa.cuenta.pagos) {
    if (p.estado === "CONFIRMADO") confirmadas += p.propina;
    else porConfirmar += p.propina;
  }
  return { confirmadas, porConfirmar };
}

/**
 * Las propinas en el resumen de la mesa: "Propinas $2.500.", "Propinas $2.500, más $700 por confirmar."
 * o "Propinas por confirmar $700.". null si no hay ninguna.
 */
export function resumenDePropinas({ confirmadas, porConfirmar }: { confirmadas: number; porConfirmar: number }): string | null {
  if (confirmadas === 0 && porConfirmar === 0) return null;
  if (confirmadas === 0) return `Propinas por confirmar ${pesos(porConfirmar)}.`;
  return `Propinas ${pesos(confirmadas)}${porConfirmar > 0 ? `, más ${pesos(porConfirmar)} por confirmar` : ""}.`;
}

/**
 * Lo pendiente para cerrar que la vista ya conoce (consumo sin pagar, pagos por confirmar, pedidos sin
 * entregar), para mostrarlo desde el primer toque en "Cerrar mesa". null si no hay nada. El servidor
 * revisa otra vez al cerrar (409 CIERRE_CON_PENDIENTES), por si algo cambió mientras tanto.
 */
export function pendientesConocidos(mesa: MesaPersonal): PendientesDeCierre | null {
  const sinPagar = mesa.cuenta.partes.filter((p) => p.estado === "SIN_PAGAR").map((p) => ({ nombre: p.nombre, monto: p.consumo }));
  const pagosPorConfirmar = mesa.cuenta.pagos.filter((p) => p.estado === "AVISADO").length;
  const pedidosSinEntregar = mesa.pedidos.length;
  return sinPagar.length > 0 || pagosPorConfirmar > 0 || pedidosSinEntregar > 0 ? { sinPagar, pagosPorConfirmar, pedidosSinEntregar } : null;
}
