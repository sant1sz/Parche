"use client";

import { useState } from "react";
import { confirmarPago, rechazarPago, reabrirCuenta, registrarPago } from "@/lib/cuenta";
import { NOMBRE_DEL_METODO, propinasDeLaMesa, resumenDePropinas, totalConPropina } from "@/lib/cuenta-logica";
import { formatearPesos } from "@/lib/formato";
import type { MesaPersonal } from "@/lib/mesa";

const ESTADO_PARTE = { SIN_PAGAR: "Sin pagar", POR_CONFIRMAR: "Pago por confirmar", PAGADO: "Pagado" } as const;

/** Lo que la cuenta necesita de la mesa: también sirve para una mesa cerrada con saldo (Saldos.tsx). */
type MesaDeLaCuenta = Pick<MesaPersonal, "idSesion" | "estado" | "cuenta">;

/** "Ana y Beto", "Ana, Beto y Caro". */
function enumerar(nombres: string[]): string {
  return nombres.length <= 1 ? (nombres[0] ?? "") : `${nombres.slice(0, -1).join(", ")} y ${nombres.at(-1)}`;
}

/**
 * La cuenta de una mesa en la vista del mesero: lo que falta, los pagos por confirmar ("Confirmar",
 * "No llegó"), registrar un cobro y reabrir la cuenta. Docs: docs/diseno, "La cuenta y el pago".
 *
 * @param mostrarFalta "Falta $25.000" junto al título; un saldo pendiente ya lo dice junto al número de la mesa
 */
export function CuentaDeMesa({
  mesa,
  ocupado,
  hacer,
  alCambiar,
  mostrarFalta = true,
  nivelDelTitulo = "h3",
}: {
  mesa: MesaDeLaCuenta;
  ocupado: boolean;
  hacer: (accion: () => Promise<void>) => Promise<void>;
  alCambiar: (mesa: MesaPersonal) => void;
  mostrarFalta?: boolean;
  /** "Cuenta" va un nivel debajo del título de lo que la contiene: h3 en una mesa (h2), h4 en un saldo (h3). */
  nivelDelTitulo?: "h3" | "h4";
}) {
  const Titulo = nivelDelTitulo;
  const { cuenta } = mesa;
  const [rechazando, setRechazando] = useState<number | null>(null);
  const [registrando, setRegistrando] = useState(false);
  const sinPagar = cuenta.partes.filter((p) => p.estado === "SIN_PAGAR");
  const porConfirmar = cuenta.pagos.filter((p) => p.estado === "AVISADO");
  const confirmados = cuenta.pagos.filter((p) => p.estado === "CONFIRMADO");
  const propinas = resumenDePropinas(propinasDeLaMesa(mesa));

  if (cuenta.total === 0 && cuenta.rechazados.length === 0 && mesa.estado !== "CUENTA_PEDIDA") return null;

  return (
    <section aria-labelledby={`cuenta-${mesa.idSesion}`} className="flex flex-col gap-3">
      <div className="flex items-baseline justify-between gap-3">
        <Titulo id={`cuenta-${mesa.idSesion}`} className="text-heading">
          Cuenta
        </Titulo>
        {/* "Pagada" ya va junto al número de la mesa: aquí solo lo que falta. */}
        {mostrarFalta && !cuenta.pagada && <span className="text-label">Falta {formatearPesos(cuenta.pendiente + cuenta.porConfirmar)}</span>}
      </div>
      {/* Consumo y propinas por separado: la propina no es parte de la cuenta de la mesa. */}
      <p className="text-small text-ink-muted">
        Consumo {formatearPesos(cuenta.total)}. Pagado {formatearPesos(cuenta.pagado)}.
        {cuenta.porConfirmar > 0 && ` Por confirmar ${formatearPesos(cuenta.porConfirmar)}.`}
        {propinas && ` ${propinas}`}
      </p>

      <ul className="flex flex-col gap-1 text-small">
        {cuenta.partes.map((p) => (
          <li key={p.idComensal} className="flex justify-between gap-3">
            <span>
              {p.nombre}
              {p.retirado && <span className="text-ink-muted"> (ya no está)</span>}
              <span className="text-ink-muted">: {ESTADO_PARTE[p.estado]}</span>
            </span>
            <span className="shrink-0">{formatearPesos(p.consumo)}</span>
          </li>
        ))}
      </ul>

      {porConfirmar.map((pago) => (
        <div key={pago.id} className="flex flex-col gap-3 rounded-md border border-line p-3">
          <p className="text-body">
            {pago.pagador} avisó un pago por {NOMBRE_DEL_METODO[pago.metodo]}: {totalConPropina(pago.monto, pago.propina)}. Cubre a{" "}
            {enumerar(pago.cubre)}.
          </p>
          {rechazando === pago.id ? (
            <div className="flex flex-col gap-2">
              <p className="text-small">¿No llegó el pago de {pago.pagador}? Sus partes vuelven a quedar sin pagar.</p>
              <div className="flex gap-2">
                <button
                  type="button"
                  disabled={ocupado}
                  onClick={() =>
                    hacer(async () => {
                      alCambiar(await rechazarPago(pago.id));
                      setRechazando(null);
                    })
                  }
                  className="h-11 rounded-md bg-surface px-3 text-label"
                >
                  Sí, no llegó
                </button>
                <button type="button" onClick={() => setRechazando(null)} className="h-11 rounded-md px-3 text-label text-ink-muted">
                  Cancelar
                </button>
              </div>
            </div>
          ) : (
            <div className="flex gap-2">
              <button
                type="button"
                disabled={ocupado}
                onClick={() => hacer(async () => alCambiar(await confirmarPago(pago.id)))}
                className="h-11 rounded-md bg-ink px-3 text-label text-on-ink disabled:opacity-70"
              >
                Confirmar
              </button>
              <button type="button" disabled={ocupado} onClick={() => setRechazando(pago.id)} className="h-11 rounded-md bg-surface px-3 text-label">
                No llegó
              </button>
            </div>
          )}
        </div>
      ))}

      {confirmados.length > 0 && (
        <ul className="flex flex-col gap-1 text-small text-ink-muted">
          {confirmados.map((pago) => (
            <li key={pago.id}>
              {pago.pagador} pagó por {NOMBRE_DEL_METODO[pago.metodo]} {totalConPropina(pago.monto, pago.propina)}
              {pago.cubre.length > 1 || pago.cubre[0] !== pago.pagador ? `. Cubre a ${enumerar(pago.cubre)}` : ""}.
            </li>
          ))}
        </ul>
      )}

      {cuenta.rechazados.length > 0 && (
        <ul className="flex flex-col gap-1 text-small text-ink-muted">
          {cuenta.rechazados.map((r, i) => (
            <li key={i}>
              No llegó: el pago de {r.pagador} por {NOMBRE_DEL_METODO[r.metodo]}, {formatearPesos(r.monto)}.
            </li>
          ))}
        </ul>
      )}

      {registrando ? (
        <Registrar
          mesa={mesa}
          ocupado={ocupado}
          alCancelar={() => setRegistrando(false)}
          alRegistrar={(comensales, metodo) =>
            hacer(async () => {
              const monto = cuenta.partes.filter((p) => comensales.includes(p.idComensal)).reduce((s, p) => s + p.consumo, 0);
              alCambiar(await registrarPago(mesa.idSesion, { comensales, montoVisto: monto, propina: 0, metodo }));
              setRegistrando(false);
            })
          }
        />
      ) : (
        <div className="flex flex-wrap gap-2">
          {sinPagar.length > 0 && (
            <button type="button" disabled={ocupado} onClick={() => setRegistrando(true)} className="h-11 rounded-md bg-surface px-3 text-label">
              Registrar pago
            </button>
          )}
          {mesa.estado === "CUENTA_PEDIDA" && (
            <button
              type="button"
              disabled={ocupado}
              onClick={() => hacer(async () => alCambiar(await reabrirCuenta(mesa.idSesion)))}
              className="h-11 rounded-md bg-surface px-3 text-label"
            >
              Reabrir la cuenta
            </button>
          )}
        </div>
      )}
    </section>
  );
}

/** El mesero cobra directamente las partes que elija (efectivo, datáfono o una transferencia que ya vio). */
function Registrar({
  mesa,
  ocupado,
  alCancelar,
  alRegistrar,
}: {
  mesa: MesaDeLaCuenta;
  ocupado: boolean;
  alCancelar: () => void;
  alRegistrar: (comensales: number[], metodo: "EFECTIVO" | "TARJETA" | "BREB") => void;
}) {
  const sinPagar = mesa.cuenta.partes.filter((p) => p.estado === "SIN_PAGAR");
  const [elegidas, setElegidas] = useState<number[]>(sinPagar.map((p) => p.idComensal));
  const [metodo, setMetodo] = useState<"EFECTIVO" | "TARJETA" | "BREB">("EFECTIVO");
  // La mesa se actualiza mientras el formulario está abierto: solo cuentan y se envían las que siguen sin pagar.
  const vigentes = sinPagar.filter((p) => elegidas.includes(p.idComensal));
  const monto = vigentes.reduce((s, p) => s + p.consumo, 0);
  return (
    <div className="flex flex-col gap-3 rounded-md border border-line p-3">
      <fieldset className="flex flex-col">
        <legend className="mb-1 text-label">Partes que cobras</legend>
        {sinPagar.map((p) => (
          <label key={p.idComensal} className="flex min-h-11 items-center gap-3 text-body">
            <input
              type="checkbox"
              checked={elegidas.includes(p.idComensal)}
              onChange={() =>
                setElegidas((e) => (e.includes(p.idComensal) ? e.filter((x) => x !== p.idComensal) : [...e, p.idComensal]))
              }
              className="size-5 shrink-0 accent-ink"
            />
            <span className="flex-1">{p.nombre}</span>
            <span>{formatearPesos(p.consumo)}</span>
          </label>
        ))}
      </fieldset>
      <fieldset className="flex flex-wrap gap-x-4">
        <legend className="mb-1 text-label">Cómo pagó</legend>
        {(["EFECTIVO", "TARJETA", "BREB"] as const).map((m) => (
          <label key={m} className="flex min-h-11 items-center gap-2 text-body">
            <input type="radio" name={`metodo-${mesa.idSesion}`} checked={metodo === m} onChange={() => setMetodo(m)} className="size-5 accent-ink" />
            {m === "EFECTIVO" ? "Efectivo" : m === "TARJETA" ? "Datáfono" : "Bre-B"}
          </label>
        ))}
      </fieldset>
      <div className="flex gap-2">
        <button
          type="button"
          disabled={ocupado || vigentes.length === 0}
          onClick={() => alRegistrar(vigentes.map((p) => p.idComensal), metodo)}
          className="h-11 rounded-md bg-ink px-3 text-label text-on-ink disabled:opacity-60"
        >
          Registrar {formatearPesos(monto)}
        </button>
        <button type="button" onClick={alCancelar} className="h-11 rounded-md px-3 text-label text-ink-muted">
          Cancelar
        </button>
      </div>
    </div>
  );
}
