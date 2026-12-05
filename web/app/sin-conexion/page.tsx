import type { Metadata } from "next";
import { Logotipo } from "@/components/Logotipo";
import { IntentarDeNuevo } from "./IntentarDeNuevo";

export const metadata: Metadata = {
  title: "Sin conexión",
  robots: { index: false },
};

/**
 * Lo que muestra el service worker cuando una pantalla del personal no carga por falta de internet
 * (docs/diseno, "App instalable"). Se guarda al instalar la app; "Intentar de nuevo" vuelve a pedir la
 * pantalla que no cargó, porque esta página se muestra en su dirección.
 */
export default function PaginaSinConexion() {
  return (
    <div data-theme="noche" className="flex flex-1 flex-col bg-ground text-ink">
      <header className="px-5 pt-6">
        <Logotipo />
      </header>
      <main className="flex flex-1 flex-col justify-center gap-3 px-5 py-6">
        <h1 className="text-title">Sin conexión</h1>
        <p className="max-w-md text-body text-ink-muted">
          Parche necesita internet para mostrar las mesas y la cocina. Revisa el Wi-Fi o los datos del celular.
        </p>
      </main>
      <footer className="px-5 pb-6">
        <IntentarDeNuevo />
      </footer>
    </div>
  );
}
