"use client";

import { useEffect, useState } from "react";
import { Hoja } from "@/components/Hoja";
import type { MiLlamado, MotivoLlamado } from "@/lib/llamado";
import { NOMBRE_DEL_MOTIVO, estadoDelLlamado, llamadoActivo, puedeRecordar } from "@/lib/llamado-logica";
import { IconoDelLlamado } from "./IconoDelLlamado";

const MOTIVOS: MotivoLlamado[] = ["PREGUNTA", "CUBIERTOS", "OTRO"];

/**
 * Llamar al mesero: el motivo (opcional) y "Llamar al mesero"; con un llamado activo, su estado,
 * "Recordar al mesero" (pasados 3 minutos sin "Voy") y "Ya no lo necesito". Docs: docs/diseno,
 * "Llamar al mesero".
 */
export function HojaLlamado({
  llamado,
  ocupado,
  alLlamar,
  alRecordar,
  alCancelar,
  alCerrar,
}: {
  llamado: MiLlamado | null;
  ocupado: boolean;
  alLlamar: (motivo: MotivoLlamado | null) => void;
  alRecordar: () => void;
  alCancelar: () => void;
  alCerrar: () => void;
}) {
  const [motivo, setMotivo] = useState<MotivoLlamado | null>(null);
  // La hora, para que "Recordar al mesero" aparezca sin cerrar la hoja.
  const [ahora, setAhora] = useState(0);
  useEffect(() => {
    const tic = () => setAhora(Date.now());
    tic();
    const intervalo = window.setInterval(tic, 5_000);
    return () => window.clearInterval(intervalo);
  }, []);

  const activo = llamadoActivo(llamado);

  if (activo && llamado) {
    const recordar = puedeRecordar(llamado, ahora);
    return (
      <Hoja
        titulo="Llamar al mesero"
        alCerrar={alCerrar}
        pie={
          <div className="flex flex-col gap-3">
            {recordar && (
              <button
                type="button"
                disabled={ocupado}
                onClick={alRecordar}
                className="h-14 rounded-lg bg-ink px-4 text-label text-on-ink disabled:opacity-70"
              >
                Recordar al mesero
              </button>
            )}
            <button type="button" disabled={ocupado} onClick={alCancelar} className="h-12 rounded-lg bg-surface px-4 text-label">
              Ya no lo necesito
            </button>
          </div>
        }
      >
        <div className="flex flex-col gap-3">
          <p className="flex items-center gap-3 text-body">
            <IconoDelLlamado estado={llamado.estado} />
            <span>
              {estadoDelLlamado(llamado)}
              {llamado.motivo && <span className="text-ink-muted">: {NOMBRE_DEL_MOTIVO[llamado.motivo]}</span>}
            </span>
          </p>
          {llamado.estado === "PENDIENTE" && !recordar && (
            <p className="text-small text-ink-muted">Si en 3 minutos nadie llega, podrás recordarle al mesero.</p>
          )}
        </div>
      </Hoja>
    );
  }

  return (
    <Hoja
      titulo="Llamar al mesero"
      alCerrar={alCerrar}
      pie={
        <button
          type="button"
          disabled={ocupado}
          onClick={() => alLlamar(motivo)}
          className="h-14 w-full rounded-lg bg-ink px-4 text-label text-on-ink disabled:opacity-70"
        >
          Llamar al mesero
        </button>
      }
    >
      <fieldset className="flex flex-col gap-3">
        <legend className="mb-3 text-body">
          ¿Qué necesitas? <span className="text-ink-muted">(opcional)</span>
        </legend>
        <div className="flex flex-wrap gap-2">
          {MOTIVOS.map((m) => (
            <button
              key={m}
              type="button"
              aria-pressed={motivo === m}
              onClick={() => setMotivo((actual) => (actual === m ? null : m))}
              className={`h-12 rounded-lg px-4 text-label ${motivo === m ? "bg-ink text-on-ink" : "bg-surface text-ink"}`}
            >
              {NOMBRE_DEL_MOTIVO[m]}
            </button>
          ))}
        </div>
      </fieldset>
    </Hoja>
  );
}
