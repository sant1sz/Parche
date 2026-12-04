"use client";

import { CircleAlert } from "lucide-react";
import { useEffect, useState } from "react";
import { Hoja } from "@/components/Hoja";
import type { MiLlamado, MotivoLlamado } from "@/lib/llamado";
import {
  NOMBRE_DEL_MOTIVO,
  estadoDelLlamado,
  llamadoActivo,
  puedeRecordar,
  segundosRestantes,
  textoDeEspera,
} from "@/lib/llamado-logica";
import { IconoDelLlamado } from "./IconoDelLlamado";

const MOTIVOS: MotivoLlamado[] = ["PREGUNTA", "CUBIERTOS", "OTRO"];

/**
 * Llamar al mesero: el motivo (opcional) y "Llamar al mesero"; con un llamado activo, su estado,
 * "Recordar al mesero" (pasados 3 minutos sin "Voy") y "Ya no lo necesito". Los errores se ven aquí,
 * junto al botón; la espera después de cancelar no es un error: cuenta regresiva en ink-muted.
 * Docs: docs/diseno, "Llamar al mesero".
 */
export function HojaLlamado({
  llamado,
  segundosParaLlamar,
  version,
  ocupado,
  error,
  alLlamar,
  alRecordar,
  alCancelar,
  alCerrar,
}: {
  llamado: MiLlamado | null;
  /** Lo que dijo el servidor al traer la mesa ({@link version}). */
  segundosParaLlamar: number;
  /** Cambia con cada mesa que llega: la cuenta regresiva empieza de nuevo desde lo que dijo el servidor. */
  version: unknown;
  ocupado: boolean;
  error: string | null;
  alLlamar: (motivo: MotivoLlamado | null) => void;
  alRecordar: () => void;
  alCancelar: () => void;
  alCerrar: () => void;
}) {
  const [motivo, setMotivo] = useState<MotivoLlamado | null>(null);
  // La hora, cada segundo: para la cuenta regresiva y para que "Recordar al mesero" aparezca solo.
  const [ahora, setAhora] = useState(0);
  // Cuándo llegó la mesa, en el reloj de este celular: las esperas del servidor cuentan desde ahí.
  const [llegada, setLlegada] = useState(0);
  useEffect(() => {
    const tic = () => setAhora(Date.now());
    tic();
    const intervalo = window.setInterval(tic, 1_000);
    return () => window.clearInterval(intervalo);
  }, []);
  useEffect(() => {
    const ya = Date.now();
    // Cada mesa nueva trae los segundos de ahora: la cuenta sigue desde ahí.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setLlegada(ya);
    setAhora(ya);
  }, [segundosParaLlamar, version]);

  const errorEnLaHoja = error && (
    <p role="alert" className="flex items-start gap-2 text-small text-danger">
      <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
      {error}
    </p>
  );

  if (llamadoActivo(llamado) && llamado) {
    const recordar = puedeRecordar(llamado, llegada, ahora);
    return (
      <Hoja
        titulo="Llamar al mesero"
        alCerrar={alCerrar}
        pie={
          <div className="flex flex-col gap-3">
            {errorEnLaHoja}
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
            <button type="button" disabled={ocupado} onClick={alCancelar} className="h-12 rounded-lg bg-surface px-4 text-label disabled:opacity-70">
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

  const espera = segundosRestantes(llegada + segundosParaLlamar * 1000, ahora);
  return (
    <Hoja
      titulo="Llamar al mesero"
      alCerrar={alCerrar}
      pie={
        <div className="flex flex-col gap-3">
          {errorEnLaHoja}
          {espera > 0 && (
            <p id="espera-llamado" className="text-small text-ink-muted">
              {textoDeEspera(espera)}
            </p>
          )}
          <button
            type="button"
            disabled={ocupado || espera > 0}
            aria-describedby={espera > 0 ? "espera-llamado" : undefined}
            onClick={() => alLlamar(motivo)}
            className="h-14 w-full rounded-lg bg-ink px-4 text-label text-on-ink disabled:opacity-60"
          >
            Llamar al mesero
          </button>
        </div>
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
