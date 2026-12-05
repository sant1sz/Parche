import type { Metadata } from "next";
import { Iconos } from "./Iconos";

export const metadata: Metadata = {
  title: "Ícono de la app",
  robots: { index: false },
};

/**
 * Los íconos de la app instalable (docs/diseno, "App instalable"), dibujados con los tokens y la fuente
 * del sitio. scripts/iconos.mjs guarda cada uno como PNG en public/iconos/. No es una pantalla de Parche:
 * solo sirve para generarlos.
 */
export default function PaginaIcono() {
  return (
    <main data-theme="noche" className="flex flex-wrap items-start gap-8 bg-ground p-8">
      <Iconos />
    </main>
  );
}
