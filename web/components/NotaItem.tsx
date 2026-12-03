import { notaParaMostrar } from "@/lib/nota";

/**
 * La nota de un producto ("Sin cebolla") en su propia línea, debajo del nombre, en ink-muted. Mismo
 * formato en "Tu pedido", "La mesa", la vista del mesero y la pantalla de la cocina; en la cocina,
 * con su tamaño para leerse de lejos (docs/diseno, "Pantalla de cocina").
 */
export function NotaItem({
  nota,
  tamano = "small",
  className = "",
}: {
  nota: string | null | undefined;
  tamano?: "small" | "cocina";
  className?: string;
}) {
  const texto = notaParaMostrar(nota);
  if (!texto) return null;
  const letra = tamano === "cocina" ? "text-cocina-nota" : "text-small";
  return <span className={`block ${letra} text-ink-muted ${className}`}>{texto}</span>;
}
