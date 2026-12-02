"use client";

import { X } from "lucide-react";
import { useEffect, useId, useRef, type ReactNode } from "react";

type Props = {
  titulo: string;
  alCerrar: () => void;
  children: ReactNode;
  /** Pie fijo de la hoja (por ejemplo, la acción principal). */
  pie?: ReactNode;
};

/**
 * Hoja que sube desde abajo, para el celular: un diálogo modal. Se cierra con Escape, con la X o
 * tocando fuera. Al abrirse toma el foco y lo devuelve al cerrarse; bloquea el scroll de fondo.
 */
export function Hoja({ titulo, alCerrar, children, pie }: Props) {
  const id = useId();
  const panel = useRef<HTMLDivElement>(null);
  const cerrar = useRef(alCerrar);

  useEffect(() => {
    cerrar.current = alCerrar;
  });

  useEffect(() => {
    const anterior = document.activeElement as HTMLElement | null;
    const desbordeAnterior = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    panel.current?.focus();

    function tecla(evento: KeyboardEvent) {
      if (evento.key === "Escape") cerrar.current();
    }
    document.addEventListener("keydown", tecla);
    return () => {
      document.removeEventListener("keydown", tecla);
      document.body.style.overflow = desbordeAnterior;
      anterior?.focus?.();
    };
  }, []);

  return (
    <div className="fixed inset-0 z-30 flex items-end justify-center bg-ground/80" onClick={() => cerrar.current()}>
      <div
        ref={panel}
        role="dialog"
        aria-modal="true"
        aria-labelledby={`${id}-titulo`}
        tabIndex={-1}
        onClick={(e) => e.stopPropagation()}
        className="flex max-h-[88dvh] w-full max-w-[480px] flex-col rounded-t-lg border-t border-line bg-ground text-ink outline-none"
      >
        <div className="flex items-start justify-between gap-3 px-5 pt-5">
          <h2 id={`${id}-titulo`} className="text-title">
            {titulo}
          </h2>
          <button
            type="button"
            onClick={() => cerrar.current()}
            aria-label="Cerrar"
            className="-mt-1 -mr-2 flex size-11 shrink-0 items-center justify-center rounded-md text-ink-muted"
          >
            <X size={22} strokeWidth={2} aria-hidden="true" />
          </button>
        </div>
        <div className="flex-1 overflow-y-auto px-5 py-4">{children}</div>
        {pie && <div className="border-t border-line px-5 pt-4 pb-segura">{pie}</div>}
      </div>
    </div>
  );
}
