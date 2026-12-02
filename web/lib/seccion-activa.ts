// Qué categoría del menú se está leyendo, para marcar su chip. Sin importaciones: se prueba con node --test.

export type Medidas = {
  /** Borde superior de cada sección respecto a la ventana, en el orden del menú (px). */
  tops: number[];
  /** Alto visible de la ventana (px). */
  alto: number;
  /** Cuánto falta para llegar al final de la página (px). */
  restante: number;
  /** Cuánto se puede desplazar la página en total (px). 0 si el menú cabe en la pantalla. */
  maximo: number;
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
 * El tramo nunca es más largo que todo el recorrido de la página: con poco recorrido, la línea baja más
 * rápido y llega igual al borde inferior al final. Un menú que cabe en la pantalla (sin recorrido)
 * deja la línea en su lugar: la primera sección queda activa.
 */
export function seccionActiva({ tops, alto, restante, linea, maximo }: Medidas): number {
  const tramo = Math.max(0, Math.min(alto - linea, maximo));
  const falta = Math.max(0, restante);
  const avance = tramo > 0 && falta < tramo ? (tramo - falta) / tramo : 0;
  const lineaEfectiva = linea + Math.max(0, alto - linea) * avance;
  let activa = 0;
  tops.forEach((top, i) => {
    if (top <= lineaEfectiva) activa = i;
  });
  return activa;
}
