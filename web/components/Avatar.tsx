// Avatar de un comensal (docs/diseno/sistema-de-diseno.md, "Colores de comensal"):
// - en el celular de cada comensal, él es "Tú" en accent y los demás alternan comensal-2 y
//   comensal-3 en su orden de llegada;
// - en las vistas del personal, los colores son fijos por orden de llegada a la mesa.
// El color nunca va solo: siempre con las iniciales (y el nombre al lado).

export type ColorComensal = "accent" | "comensal-2" | "comensal-3";

// Clases completas y literales para que Tailwind las detecte.
const RELLENO: Record<ColorComensal, string> = {
  accent: "bg-accent",
  "comensal-2": "bg-comensal-2",
  "comensal-3": "bg-comensal-3",
};

const SECUENCIA: ColorComensal[] = ["accent", "comensal-2", "comensal-3"];

/** Vistas del personal: el primero en llegar es accent, el segundo comensal-2, el tercero comensal-3, y se repite. */
export function colorFijo(orden: number): ColorComensal {
  return SECUENCIA[(orden - 1) % SECUENCIA.length];
}

/**
 * Celular del comensal: él es accent; los demás, por orden de llegada, alternan comensal-2 y comensal-3.
 * {@code posicion} es la posición de la persona entre los demás (0 = el primero que no es él).
 */
export function colorRelativo(esYo: boolean, posicion: number): ColorComensal {
  if (esYo) return "accent";
  return posicion % 2 === 0 ? "comensal-2" : "comensal-3";
}

export function iniciales(nombre: string): string {
  const palabras = nombre.trim().split(/\s+/).filter(Boolean);
  const letras = palabras.slice(0, 2).map((p) => p[0]?.toLocaleUpperCase("es-CO") ?? "");
  return letras.join("") || "?";
}

type Props = {
  nombre: string;
  color: ColorComensal;
  /** "Tú" en vez de las iniciales, para el propio comensal. */
  esYo?: boolean;
  tamano?: "md" | "lg";
};

export function Avatar({ nombre, color, esYo = false, tamano = "md" }: Props) {
  const medida = tamano === "lg" ? "size-12" : "size-11";
  return (
    <span
      className={`flex ${medida} shrink-0 items-center justify-center rounded-pill text-label text-on-accent ${RELLENO[color]}`}
      aria-hidden="true"
      title={nombre}
    >
      {esYo ? "Tú" : iniciales(nombre)}
    </span>
  );
}
