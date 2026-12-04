"use client";

import { CircleAlert } from "lucide-react";
import { useState } from "react";
import { Hoja } from "@/components/Hoja";
import { ErrorApi } from "@/lib/api";
import { formatearPesos } from "@/lib/formato";
import type { PendientesDeCierre } from "@/lib/mesa";

/** "Beto no ha pagado $18.000.", "1 pago por confirmar.", "1 pedido sin entregar." */
export function ListaDePendientes({ pendientes }: { pendientes: PendientesDeCierre }) {
  return (
    <ul className="flex list-disc flex-col gap-1 pl-5 text-small">
      {pendientes.sinPagar.map((p) => (
        <li key={p.nombre}>
          {p.nombre} no ha pagado {formatearPesos(p.monto)}.
        </li>
      ))}
      {pendientes.pagosPorConfirmar > 0 && (
        <li>{pendientes.pagosPorConfirmar === 1 ? "1 pago" : `${pendientes.pagosPorConfirmar} pagos`} por confirmar.</li>
      )}
      {pendientes.pedidosSinEntregar > 0 && (
        <li>{pendientes.pedidosSinEntregar === 1 ? "1 pedido" : `${pendientes.pedidosSinEntregar} pedidos`} sin entregar.</li>
      )}
    </ul>
  );
}

/** Si la sesión anterior deja plata por cobrar (y no solo pedidos sin entregar): pasa a "Saldos pendientes". */
export const dejaSaldo = (p: PendientesDeCierre) => p.sinPagar.length > 0 || p.pagosPorConfirmar > 0;

/**
 * "Pendientes de antes": la mesa lleva más de 2 horas sin actividad y tiene algo pendiente, y alguien quiere
 * confirmar a una persona en ella (o abrirla). Puede ser el mismo grupo o uno nuevo que se sentó en una mesa
 * que nadie cerró. Docs: docs/diseno, "Modo mesero".
 *
 * @param para  "confirmar a Ana" o "abrirla": completa "Revísala antes de …"
 * @param mismo el texto y la acción de "Es el mismo grupo" (la destacada: es el caso más común)
 * @param nuevo el texto y la acción de "Es un grupo nuevo" (cierra la anterior)
 */
export function HojaPendientesDeAntes({
  numeroMesa,
  pendientes,
  para,
  mismo,
  nuevo,
  alCerrar,
}: {
  numeroMesa: number;
  pendientes: PendientesDeCierre;
  para: string;
  mismo: { texto: string; accion: () => Promise<void> | void };
  nuevo: { texto: string; accion: () => Promise<void> };
  alCerrar: () => void;
}) {
  const [ocupado, setOcupado] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function hacer(accion: () => Promise<void> | void) {
    setOcupado(true);
    setError(null);
    try {
      await accion();
    } catch (e) {
      setError(e instanceof ErrorApi ? e.message : "No pudimos hacerlo. Intenta de nuevo.");
    } finally {
      setOcupado(false);
    }
  }

  return (
    <Hoja
      titulo="Pendientes de antes"
      alCerrar={alCerrar}
      pie={
        <div className="flex flex-col gap-2">
          {error && (
            <p role="alert" className="flex items-start gap-2 text-small text-danger">
              <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
              {error}
            </p>
          )}
          <button
            type="button"
            disabled={ocupado}
            onClick={() => void hacer(mismo.accion)}
            className="h-12 rounded-lg bg-ink px-4 text-label text-on-ink disabled:opacity-70"
          >
            {mismo.texto}
          </button>
          <button
            type="button"
            disabled={ocupado}
            onClick={() => void hacer(nuevo.accion)}
            className="h-12 rounded-lg bg-surface px-4 text-label disabled:opacity-70"
          >
            {nuevo.texto}
          </button>
          <button type="button" onClick={alCerrar} className="h-12 rounded-lg px-4 text-label text-ink-muted">
            Cancelar
          </button>
        </div>
      }
    >
      <div className="flex flex-col gap-3">
        <p className="text-body">
          La mesa {numeroMesa} tiene pendientes de antes. Revísala antes de {para}.
        </p>
        <ListaDePendientes pendientes={pendientes} />
        {dejaSaldo(pendientes) && (
          <p className="text-small text-ink-muted">Si es un grupo nuevo, cerrar la anterior no pierde nada: su saldo pasa a Saldos pendientes.</p>
        )}
      </div>
    </Hoja>
  );
}
