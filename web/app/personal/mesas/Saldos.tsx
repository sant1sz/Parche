"use client";

import { CircleAlert, TriangleAlert } from "lucide-react";
import { useState } from "react";
import { ErrorApi } from "@/lib/api";
import { formatearPesos } from "@/lib/formato";
import { hace, type CuentaMesa } from "@/lib/mesa";
import { darPorPerdido, type SaldoPendiente } from "@/lib/saldos";
import { darPorPerdidoPara, faltaDe } from "@/lib/saldos-logica";
import type { Rol } from "@/lib/sesion";
import { CuentaDeMesa } from "./CuentaDeMesa";

/**
 * "Saldos pendientes": mesas cerradas de los últimos 30 días con plata por cobrar. Se cobran como una
 * mesa abierta; el dueño puede darlas por perdidas. Docs: docs/diseno, "Modo mesero".
 */
export function SaldosPendientes({
  saldos,
  rol,
  alCambiar,
  alRecargar,
}: {
  saldos: SaldoPendiente[];
  rol: Rol;
  /** La cuenta nueva de un saldo (null: ya no tiene nada por cobrar y sale de la lista). */
  alCambiar: (idSesion: number, cuenta: CuentaMesa | null) => void;
  alRecargar: () => void;
}) {
  if (saldos.length === 0) return null;
  return (
    <section aria-labelledby="saldos" className="flex flex-col gap-4">
      <div className="flex flex-col gap-1">
        <h2 id="saldos" className="text-title">
          Saldos pendientes
        </h2>
        <p className="text-small text-ink-muted">Mesas cerradas con plata pendiente, de los últimos 30 días.</p>
      </div>
      <ul className="grid gap-6 md:grid-cols-2 xl:grid-cols-3">
        {saldos.map((saldo) => (
          <TarjetaSaldo key={saldo.idSesion} saldo={saldo} rol={rol} alCambiar={alCambiar} alRecargar={alRecargar} />
        ))}
      </ul>
    </section>
  );
}

function TarjetaSaldo({
  saldo,
  rol,
  alCambiar,
  alRecargar,
}: {
  saldo: SaldoPendiente;
  rol: Rol;
  alCambiar: (idSesion: number, cuenta: CuentaMesa | null) => void;
  alRecargar: () => void;
}) {
  const [ocupado, setOcupado] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // El monto que el dueño vio al tocar "Dar por perdido": es el que se pregunta y el que se envía.
  const [perdiendo, setPerdiendo] = useState<number | null>(null);
  const { cuenta } = saldo;
  const perdido = darPorPerdidoPara(rol, cuenta);

  async function hacer(accion: () => Promise<void>) {
    setOcupado(true);
    setError(null);
    try {
      await accion();
    } catch (e) {
      setError(e instanceof ErrorApi ? e.message : "No pudimos hacerlo. Intenta de nuevo.");
      // Cambió en otra pantalla (un pago, otro lo dio por perdido): se trae la lista como está ahora.
      if (e instanceof ErrorApi && (e.status === 409 || e.status === 404)) {
        setPerdiendo(null);
        alRecargar();
      }
    } finally {
      setOcupado(false);
    }
  }

  return (
    <li className="flex flex-col gap-4 rounded-lg border border-line p-5" aria-labelledby={`saldo-${saldo.idSesion}`}>
      <div className="flex flex-col gap-1">
        <div className="flex items-baseline justify-between gap-3">
          <h3 id={`saldo-${saldo.idSesion}`} className="text-heading">
            Mesa {saldo.numeroMesa}
          </h3>
          <span className="text-label">Falta {formatearPesos(faltaDe(cuenta))}</span>
        </div>
        <span className="text-small text-ink-muted">Se cerró {hace(saldo.cerradaEn)}</span>
      </div>

      <CuentaDeMesa
        mesa={{ idSesion: saldo.idSesion, estado: "CERRADA", cuenta }}
        ocupado={ocupado}
        hacer={hacer}
        mostrarFalta={false}
        alCambiar={(mesa) => alCambiar(saldo.idSesion, faltaDe(mesa.cuenta) > 0 ? mesa.cuenta : null)}
      />

      {error && (
        <p role="alert" className="flex items-start gap-3 text-small text-danger">
          <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
          {error}
        </p>
      )}

      {perdido === "porConfirmar" && (
        <p className="text-small text-ink-muted">Primero confirma o marca &ldquo;No llegó&rdquo; en los pagos por confirmar.</p>
      )}
      {perdido === "ofrecer" &&
        (perdiendo === null ? (
          <button
            type="button"
            disabled={ocupado}
            onClick={() => setPerdiendo(cuenta.pendiente)}
            className="h-11 self-start rounded-md bg-surface px-3 text-label"
          >
            Dar por perdido
          </button>
        ) : (
          <div className="flex flex-col gap-3 rounded-md border border-line p-3">
            <p className="text-body" role="status">
              ¿Dar por perdidos {formatearPesos(perdiendo)} de la mesa {saldo.numeroMesa}? Sale de esta lista y queda registrado que
              lo hiciste tú.
            </p>
            {/* La opción segura va primero y destacada; la que no se deshace, en danger y sin relleno. */}
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => setPerdiendo(null)}
                className="h-12 min-w-32 flex-1 rounded-lg bg-ink px-4 text-label text-on-ink"
              >
                Cancelar
              </button>
              <button
                type="button"
                disabled={ocupado}
                onClick={() =>
                  hacer(async () => {
                    await darPorPerdido(saldo.idSesion, perdiendo);
                    alCambiar(saldo.idSesion, null);
                  })
                }
                className="inline-flex h-12 items-center justify-center gap-2 rounded-lg px-3 text-label whitespace-nowrap text-danger disabled:opacity-70"
              >
                <TriangleAlert size={20} strokeWidth={2} aria-hidden="true" className="shrink-0" />
                Dar por perdido
              </button>
            </div>
          </div>
        ))}
    </li>
  );
}
