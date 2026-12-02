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
