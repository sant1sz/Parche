import type { Metadata } from "next";

export const metadata: Metadata = {
  title: "Ícono de la app",
  robots: { index: false },
};

/**
 * Los íconos de la app instalable (docs/diseno, "App instalable"), dibujados con los tokens y la fuente
 * del sitio. scripts/iconos.mjs les toma una captura a cada uno y escribe los PNG de public/iconos/. No
 * es una pantalla de Parche: solo sirve para generarlos.
 */
const ICONOS = [
  { id: "icono-512", lado: 512, escala: 1 },
  { id: "icono-192", lado: 192, escala: 1 },
  { id: "apple-touch-icon", lado: 180, escala: 1 },
  // Maskable: Android recorta todo lo que queda fuera del círculo central del 80 %.
  { id: "icono-maskable-512", lado: 512, escala: 0.72 },
] as const;

export default function PaginaIcono() {
  return (
    <main data-theme="noche" className="flex flex-wrap items-start gap-8 bg-ground p-8">
      {ICONOS.map(({ id, lado, escala }) => (
        <div
          key={id}
          id={id}
          data-lado={lado}
          className="relative shrink-0 overflow-hidden bg-ground"
          style={{ width: lado, height: lado }}
        >
          <Letra lado={lado} escala={escala} />
        </div>
      ))}
    </main>
  );
}

/**
 * La "p" del logotipo. El tamaño y la posición salen de la letra, no de la caja: el ojo de la "p" queda
 * un poco arriba del centro y el trazo baja, para que el conjunto se vea centrado.
 */
function Letra({ lado, escala }: { lado: number; escala: number }) {
  const tamano = lado * 0.98 * escala;
  return (
    <span
      aria-hidden="true"
      translate="no"
      className="absolute left-1/2 font-display font-extrabold text-accent-text"
      style={{
        fontSize: tamano,
        lineHeight: 1,
        // La caja de la línea mide un em; la letra (ojo y trazo) ocupa su parte de abajo. Se sube para
        // centrar lo que se ve, no la caja.
        top: lado / 2,
        transform: `translate(-50%, -${0.64 * tamano}px)`,
        letterSpacing: 0,
      }}
    >
      p
    </span>
  );
}
