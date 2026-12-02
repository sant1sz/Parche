// Iniciales de un comensal para su avatar. Sin importaciones: se prueba con node --test.

/** Partículas que no cuentan para las iniciales en medio del nombre (igual que en el backend). */
const PARTICULAS = new Set(["de", "del", "la", "las", "los", "y", "e"]);

/**
 * Hasta dos iniciales en mayúscula: la primera palabra y la siguiente que no sea una partícula.
 * "Juan de la Cruz" → "JC", "María José" → "MJ", "De la Torre" → "DT", "Beto" → "B".
 */
export function iniciales(nombre: string): string {
  const palabras = nombre.trim().split(/\s+/).filter(Boolean);
  const cuentan = palabras.filter((palabra, i) => i === 0 || !PARTICULAS.has(palabra.toLocaleLowerCase("es-CO")));
  const letras = cuentan.slice(0, 2).map((palabra) => palabra[0]?.toLocaleUpperCase("es-CO") ?? "");
  return letras.join("") || "?";
}
