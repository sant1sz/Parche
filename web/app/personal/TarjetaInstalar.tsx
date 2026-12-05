"use client";

import { Download, Share } from "lucide-react";
import { useSyncExternalStore } from "react";
import {
  instalar,
  leerInstalacion,
  leerInstalacionEnServidor,
  ocultarInvitacion,
  suscribirInstalacion,
} from "@/lib/instalacion";

/**
 * "Parche en tu celular" (docs/diseno, "App instalable"): invita a instalar la app desde el inicio del
 * personal, nunca con una ventana automática. En Android y Chrome usa el diálogo del navegador; en el
 * iPhone, que no lo tiene, explica los pasos. Si ya está instalada, o el usuario tocó "Ahora no", no
 * aparece.
 */
export function TarjetaInstalar() {
  const { invitacion } = useSyncExternalStore(suscribirInstalacion, leerInstalacion, leerInstalacionEnServidor);
  if (!invitacion) return null;

  return (
    <section aria-labelledby="instalar-titulo" className="mt-3 flex flex-col gap-3 rounded-lg border border-line p-4">
      <h2 id="instalar-titulo" className="text-heading">
        Parche en tu celular
      </h2>

      {invitacion === "instalar" ? (
        <p className="text-body text-ink-muted">Instálala para abrirla desde el inicio, como cualquier app.</p>
      ) : (
        <ol className="flex list-decimal flex-col gap-2 pl-6 text-body text-ink-muted marker:text-ink">
          <li>
            Toca Compartir <Share size={18} strokeWidth={2} aria-hidden="true" className="inline align-text-bottom text-ink" />{" "}
            en la barra de Safari.
          </li>
          <li>Elige &quot;Agregar a inicio&quot;.</li>
          <li>Abre Parche desde el ícono e ingresa otra vez: la app no comparte la sesión con Safari.</li>
        </ol>
      )}

      <div className="flex flex-wrap items-center gap-2">
        {invitacion === "instalar" && (
          <button
            type="button"
            onClick={() => void instalar()}
            className="flex h-12 items-center justify-center gap-2 rounded-md bg-surface px-4 text-label text-ink"
          >
            <Download size={20} strokeWidth={2} aria-hidden="true" />
            Instalar Parche
          </button>
        )}
        <button
          type="button"
          onClick={ocultarInvitacion}
          // Solo (en el iPhone), se alinea con el texto de arriba; el relleno sigue siendo área de toque.
          className={`flex h-12 items-center px-3 text-label text-ink-muted ${invitacion === "iphone" ? "-ml-3" : ""}`}
        >
          Ahora no
        </button>
      </div>
    </section>
  );
}
