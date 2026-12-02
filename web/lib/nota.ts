// Cómo se muestra la nota de un producto ("sin cebolla"), igual en el celular del cliente y en la
// pantalla de la cocina. Solo cambia cómo se ve: la nota se guarda tal como la escribió el cliente.
// Sin importaciones: se prueba con node --test.

/** Primera letra en mayúscula; el resto, tal cual. "sin cebolla" → "Sin cebolla". Vacía → null. */
export function notaParaMostrar(nota: string | null | undefined): string | null {
  const limpia = nota?.trim();
  if (!limpia) return null;
  const primera = String.fromCodePoint(limpia.codePointAt(0)!);
  return primera.toLocaleUpperCase("es-CO") + limpia.slice(primera.length);
}
