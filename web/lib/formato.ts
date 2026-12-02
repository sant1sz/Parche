const pesos = new Intl.NumberFormat("es-CO", { maximumFractionDigits: 0 });

/** Precio en pesos colombianos con punto de miles y sin decimales: 14000 → "$14.000". */
export function formatearPesos(valor: number): string {
  return `$${pesos.format(valor)}`;
}
