// Qué categoría del menú se está leyendo, para marcar su chip. Sin importaciones: se prueba con node --test.

export type Medidas = {
  /** Borde superior de cada sección respecto a la ventana, en el orden del menú (px). */
  tops: number[];
  /** Alto visible de la ventana (px). */
  alto: number;
  /** Cuánto falta para llegar al final de la página (px). */
  restante: number;
  /** Línea de lectura: una sección está activa cuando su borde superior la cruza (px desde arriba). */
  linea: number;
};

/**
 * Índice de la sección activa: la última cuyo borde superior ya pasó la línea de lectura.
 *
 * Cerca del final, las últimas secciones no alcanzan a subir hasta la línea porque la página se acaba
 * antes. Por eso, en el último tramo (tan largo como la distancia entre la línea y el borde inferior),
 * la línea baja lo mismo que avanza el scroll: las secciones cortas se activan en orden, sin saltarse
 * ninguna, y al llegar al final la línea está en el borde inferior y queda activa la última sección.
 */
export function seccionActiva({ tops, alto, restante, linea }: Medidas): number {
  const tramo = Math.max(0, alto - linea);
  const falta = Math.max(0, restante);
  const lineaEfectiva = falta < tramo ? linea + (tramo - falta) : linea;
  let activa = 0;
  tops.forEach((top, i) => {
    if (top <= lineaEfectiva) activa = i;
  });
  return activa;
}
