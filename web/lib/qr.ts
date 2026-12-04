// Dibujar un código QR a partir de sus módulos (los manda el backend, generados con ZXing).
// Sin importaciones a propósito: se prueba con el ejecutor de pruebas de Node (lib/qr.test.ts).

/** El margen claro alrededor del código, en módulos: lo que piden las cámaras (docs/diseno, "Códigos QR"). */
export const MARGEN_QR = 4;

/**
 * El trazo SVG de los módulos oscuros, ya corrido por el margen: cada tramo seguido de "1" de una fila es
 * un rectángulo. lado es el ancho del viewBox con el margen incluido.
 */
export function trazoDelQr(modulos: readonly string[], margen: number = MARGEN_QR): { lado: number; trazo: string } {
  const partes: string[] = [];
  modulos.forEach((fila, y) => {
    let x = 0;
    while (x < fila.length) {
      if (fila[x] !== "1") {
        x += 1;
        continue;
      }
      let fin = x;
      while (fin < fila.length && fila[fin] === "1") fin += 1;
      partes.push(`M${x + margen} ${y + margen}h${fin - x}v1h-${fin - x}z`);
      x = fin;
    }
  });
  return { lado: modulos.length + 2 * margen, trazo: partes.join("") };
}
