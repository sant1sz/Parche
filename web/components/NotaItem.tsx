import { notaParaMostrar } from "@/lib/nota";

/**
 * La nota de un producto ("Sin cebolla") en su propia línea, debajo del nombre, en small
 * ink-muted. Mismo formato en "Tu pedido", "La mesa" y la pantalla de la cocina (bloque 7).
 */
export function NotaItem({ nota, className = "" }: { nota: string | null | undefined; className?: string }) {
  const texto = notaParaMostrar(nota);
  if (!texto) return null;
  return <span className={`block text-small text-ink-muted ${className}`}>{texto}</span>;
}
