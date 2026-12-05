"use client";

import { RotateCw } from "lucide-react";

/** Vuelve a pedir la pantalla que no cargó (esta página se muestra en su dirección). */
export function IntentarDeNuevo() {
  return (
    <button
      type="button"
      onClick={() => window.location.reload()}
      className="flex h-14 w-full items-center justify-center gap-2 rounded-lg bg-accent px-4 text-label text-on-accent md:w-auto"
    >
      <RotateCw size={20} strokeWidth={2} aria-hidden="true" />
      Intentar de nuevo
    </button>
  );
}
