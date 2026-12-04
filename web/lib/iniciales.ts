// Iniciales de un comensal para su avatar. Sin importaciones: se prueba con node --test.

/** Partículas que no cuentan para las iniciales en medio del nombre (igual que en el backend). */
const PARTICULAS = new Set(["de", "del", "la", "las", "los", "y", "e"]);

/**
 * Hasta dos iniciales en mayúscula: la primera palabra y la siguiente que no sea una partícula.
 * "Juan de la Cruz" → "JC", "María José" → "MJ", "De la Torre" → "DT", "Beto" → "B".
 * Cada palabra aporta su primera letra o número, sin signos: la parte aparte "Ana (2)" → "A2".
 */
export function iniciales(nombre: string): string {
  const palabras = nombre.trim().split(/\s+/).filter(Boolean);
  const cuentan = palabras.filter((palabra, i) => i === 0 || !PARTICULAS.has(palabra.toLocaleLowerCase("es-CO")));
  const letras = cuentan
    .map((palabra) => palabra.match(/[\p{L}\p{N}]/u)?.[0] ?? "")
    .filter(Boolean)
    .slice(0, 2)
    .map((letra) => letra.toLocaleUpperCase("es-CO"));
  return letras.join("") || "?";
}
