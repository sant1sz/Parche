"use client";

import { Download, Share } from "lucide-react";
import { useEffect, useRef, useState, useSyncExternalStore } from "react";
import {
  instalar,
  leerInstalacion,
  leerInstalacionEnServidor,
  mostrarInvitacion,
  ocultarInvitacion,
  suscribirInstalacion,
} from "@/lib/instalacion";

/**
 * "Parche en tu celular" (docs/diseno, "App instalable"): invita a instalar la app desde el inicio del
 * personal, nunca con una ventana automática. En Android y Chrome usa el diálogo del navegador; en el
 * iPhone, que no lo tiene, explica los pasos. "Ahora no" la oculta por 7 días y deja en su lugar el
 * enlace "Instalar en el celular", que la vuelve a mostrar. Con la app instalada no aparece nada.
 *
 * alQuedarVacia: si después de un toque no queda ni la tarjeta ni el enlace (se instaló, o se canceló el
 * diálogo del navegador), el foco pasa a donde diga la pantalla, para no perderse.
 */
export function TarjetaInstalar({ alQuedarVacia }: { alQuedarVacia: () => void }) {
  const { tarjeta, enlace } = useSyncExternalStore(suscribirInstalacion, leerInstalacion, leerInstalacionEnServidor);
  // Al cambiar entre la tarjeta y el enlace, el botón tocado desaparece: el foco pasa al que aparece.
  const [enfocar, setEnfocar] = useState<"tarjeta" | "enlace" | null>(null);
  const titulo = useRef<HTMLHeadingElement>(null);
  const botonEnlace = useRef<HTMLButtonElement>(null);

  // Solo después de un toque, y una vez: un cambio que llegue después (otro aviso del navegador) no
  // mueve el foco.
  useEffect(() => {
    if (!enfocar) return;
    if (enfocar === "tarjeta" && tarjeta) titulo.current?.focus();
    else if (enfocar === "enlace" && enlace) botonEnlace.current?.focus();
    else if (!tarjeta && !enlace) alQuedarVacia();
    else return; // Todavía no cambió (por ejemplo, el diálogo del navegador sigue abierto).
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setEnfocar(null);
  }, [enfocar, tarjeta, enlace, alQuedarVacia]);

  if (enlace) {
    return (
      <button
        ref={botonEnlace}
        type="button"
        onClick={() => {
          setEnfocar("tarjeta");
          mostrarInvitacion();
        }}
        className="-ml-1 flex h-11 items-center gap-2 self-start px-1 text-small text-ink-muted underline underline-offset-4"
      >
        <Download size={16} strokeWidth={2} aria-hidden="true" />
        Instalar en el celular
      </button>
    );
  }
  if (!tarjeta) return null;

  return (
    <section aria-labelledby="instalar-titulo" className="mt-3 flex flex-col gap-3 rounded-lg border border-line p-4">
      <h2 id="instalar-titulo" ref={titulo} tabIndex={-1} className="text-heading outline-none">
        Parche en tu celular
      </h2>

      {tarjeta === "instalar" ? (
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
        {tarjeta === "instalar" && (
          <button
            type="button"
            onClick={() => {
              setEnfocar("enlace");
              void instalar();
            }}
            className="flex h-12 items-center justify-center gap-2 rounded-md bg-surface px-4 text-label text-ink"
          >
            <Download size={20} strokeWidth={2} aria-hidden="true" />
            Instalar Parche
          </button>
        )}
        <button
          type="button"
          onClick={() => {
            setEnfocar("enlace");
            ocultarInvitacion();
          }}
          // Solo (en el iPhone), se alinea con el texto de arriba; el relleno sigue siendo área de toque.
          className={`flex h-12 items-center px-3 text-label text-ink-muted ${tarjeta === "iphone" ? "-ml-3" : ""}`}
        >
          Ahora no
        </button>
      </div>
    </section>
  );
}
