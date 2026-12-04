"use client";

import { BellOff, BellRing } from "lucide-react";
import { useState } from "react";
import { ErrorApi } from "@/lib/api";
import { espera } from "@/lib/cocina-logica";
import { llamadoAtendido, voyAlLlamado } from "@/lib/llamado";
import { minutosEsperando, motivoEscrito, primerNombre, type LlamadoConMesa } from "@/lib/llamado-logica";
import type { MesaPersonal } from "@/lib/mesa";

/**
 * Los llamados al mesero de todas las mesas, del más antiguo al más nuevo, arriba de la lista de mesas.
 * Docs: docs/diseno, "Llamar al mesero".
 */
export function ListaDeLlamados({
  llamados,
  ahora,
  alCambiar,
  alRecargar,
}: {
  llamados: LlamadoConMesa[];
  ahora: number;
  alCambiar: (mesa: MesaPersonal) => void;
  alRecargar: () => Promise<unknown>;
}) {
  const [ocupado, setOcupado] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);

  if (llamados.length === 0) return null;

  async function hacer(idLlamado: number, accion: () => Promise<MesaPersonal>) {
    setOcupado(idLlamado);
    setError(null);
    try {
      alCambiar(await accion());
    } catch (e) {
      setError(e instanceof ErrorApi ? e.message : "No pudimos hacerlo. Intenta de nuevo.");
      // Otro mesero ya va, o el llamado terminó: se trae la lista como está ahora.
      if (e instanceof ErrorApi && (e.status === 409 || e.status === 404)) void alRecargar();
    } finally {
      setOcupado(null);
    }
  }

  return (
    <section aria-labelledby="llamados" className="flex flex-col gap-3">
      <h2 id="llamados" className="flex items-center gap-2 text-heading">
        <BellRing size={22} strokeWidth={2} aria-hidden="true" />
        Llamados
      </h2>
      {error && (
        <p role="alert" className="text-small text-danger">
          {error}
        </p>
      )}
      <ul className="grid gap-3 md:grid-cols-2 xl:grid-cols-3">
        {llamados.map((l) => {
          const esperando = minutosEsperando(l, ahora);
          return (
            <li key={l.id} className="flex flex-col overflow-hidden rounded-lg border border-line">
              {/* Sin "Voy" hace 2 minutos o más: la franja de la cocina, con el tiempo escrito. */}
              {esperando !== null && (
                <p className="franja-nuevo px-4 py-2 text-label">Esperando {esperando} min</p>
              )}
              <div className="flex flex-col gap-3 p-4">
                <div className="flex items-baseline justify-between gap-3">
                  <h3 className="text-heading">Mesa {l.numeroMesa}</h3>
                  <span className="text-small text-ink-muted">{espera(l.creadoEn, ahora)}</span>
                </div>
                <p className="text-body">
                  {l.comensal}
                  {l.sinConfirmar && <span className="text-ink-muted"> (sin confirmar)</span>}: {motivoEscrito(l.motivo)}
                </p>
                {l.enCaminoPor && <p className="text-small text-ink-muted">Va {primerNombre(l.enCaminoPor)}</p>}
                <div className="flex flex-wrap gap-2">
                  {l.estado === "PENDIENTE" && (
                    <button
                      type="button"
                      disabled={ocupado !== null}
                      onClick={() => void hacer(l.id, () => voyAlLlamado(l.id))}
                      className="h-12 min-w-24 rounded-lg bg-ink px-4 text-label text-on-ink disabled:opacity-70"
                    >
                      Voy
                    </button>
                  )}
                  <button
                    type="button"
                    disabled={ocupado !== null}
                    onClick={() => void hacer(l.id, () => llamadoAtendido(l.id))}
                    className="h-12 rounded-lg bg-surface px-4 text-label disabled:opacity-70"
                  >
                    Atendido
                  </button>
                </div>
              </div>
            </li>
          );
        })}
      </ul>
    </section>
  );
}

/** Mientras el audio no esté activo: el aviso y "Activar sonido" (el navegador exige un toque). */
export function AvisoDeSonido({ alActivar }: { alActivar: () => void }) {
  return (
    <div className="flex flex-col gap-3 rounded-lg border border-line p-4 sm:flex-row sm:items-center sm:justify-between">
      <p className="flex items-start gap-3 text-body">
        <BellOff size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
        <span>
          Activa el sonido para oír los llamados.{" "}
          <span className="text-ink-muted">Solo suena con esta vista abierta y la pantalla encendida.</span>
        </span>
      </p>
      <button type="button" onClick={alActivar} className="h-12 shrink-0 rounded-lg bg-ink px-4 text-label text-on-ink">
        Activar sonido
      </button>
    </div>
  );
}
