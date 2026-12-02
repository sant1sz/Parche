type Props = {
  /** Estilo de texto del sistema: "title" en encabezados, "display" cuando es protagonista. */
  tamano?: "title" | "display";
  className?: string;
};

/**
 * Logotipo de Parche: la palabra "parche" en minúsculas, Bricolage Grotesque 800, color
 * accent-text (docs/diseno/sistema-de-diseno.md). Todavía no hay logo gráfico.
 */
// Clases completas y literales para que Tailwind las detecte.
const ESTILO = {
  title: "text-title",
  display: "text-display",
} as const;

export function Logotipo({ tamano = "title", className = "" }: Props) {
  return (
    <span className={`${ESTILO[tamano]} font-extrabold text-accent-text ${className}`} translate="no">
      parche
    </span>
  );
}
