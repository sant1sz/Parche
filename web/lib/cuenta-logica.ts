// La cuenta: lo que no depende del navegador. Sin importaciones de valores: se prueba con node --test
// (lib/cuenta-logica.test.ts). Las reglas de montos son las mismas del backend (CuentaService).
import type { CuentaComensal, MetodoPago, ParteCuenta } from "./cuenta.ts";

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

/** Lo que suman las partes elegidas. */
export function montoDe(cuenta: CuentaComensal, elegidas: ReadonlySet<number>): number {
  return cuenta.partes.filter((p) => elegidas.has(p.idComensal)).reduce((suma, p) => suma + p.consumo, 0);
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
