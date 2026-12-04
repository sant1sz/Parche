"use client";

import { CircleAlert } from "lucide-react";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { Avatar, colorFijo } from "@/components/Avatar";
import { Hoja } from "@/components/Hoja";
import { ErrorApi } from "@/lib/api";
import type { MesaPersonal, PendientesDeAntes } from "@/lib/mesa";
import { abrirMesa, agregarPersona, mesasDelLocal, type MesaDelLocal } from "@/lib/mesero";

/** La ruta de "Pedir para…" de una persona de la mesa. */
export const rutaPedir = (idSesion: number, idComensal: number) => `/personal/mesas/${idSesion}/pedir/${idComensal}`;

function mensajeDe(e: unknown): string {
  return e instanceof ErrorApi ? e.message : "No pudimos hacerlo. Intenta de nuevo.";
}

function ErrorEnLaHoja({ mensaje }: { mensaje: string | null }) {
  if (!mensaje) return null;
  return (
    <p role="alert" className="flex items-start gap-2 text-small text-danger">
      <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
      {mensaje}
    </p>
  );
}

/**
 * "Abrir mesa": las mesas del negocio en una cuadrícula; las ocupadas no se tocan. Tocar una libre la abre
 * sin que nadie escanee (por ejemplo, un grupo sin celulares). Una ocupada con pendientes de antes ("Revisar")
 * sí se toca: abre la hoja para decidir si es el mismo grupo. Docs: docs/diseno, "Modo mesero".
 */
export function HojaAbrirMesa({
  alAbrir,
  alPendientes,
  alCerrar,
}: {
  alAbrir: (mesa: MesaPersonal) => void;
  alPendientes: (mesa: MesaDelLocal, pendientes: PendientesDeAntes) => void;
  alCerrar: () => void;
}) {
  const [mesas, setMesas] = useState<MesaDelLocal[] | null>(null);
  const [ocupado, setOcupado] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  // Si el mesero cierra la hoja mientras la mesa se abre, al volver la respuesta no se abre otra hoja.
  const abierta = useRef(true);
  useEffect(
    () => () => {
      abierta.current = false;
    },
    [],
  );

  async function cargar() {
    try {
      setMesas(await mesasDelLocal());
    } catch (e) {
      setError(mensajeDe(e));
    }
  }

  useEffect(() => {
    // Trae las mesas al abrir la hoja; el estado cambia cuando llega la respuesta.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void cargar();
  }, []);

  async function abrir(mesa: MesaDelLocal) {
    setOcupado(mesa.idMesa);
    setError(null);
    try {
      const nueva = await abrirMesa(mesa.idMesa);
      if (abierta.current) alAbrir(nueva);
    } catch (e) {
      if (e instanceof ErrorApi && e.codigo === "PENDIENTES_DE_ANTES") {
        if (abierta.current) alPendientes(mesa, e.datos as PendientesDeAntes);
        return;
      }
      setError(mensajeDe(e));
      // Alguien la abrió mientras tanto (escaneando u otro mesero): la cuadrícula se pone al día.
      if (e instanceof ErrorApi && e.status === 409) void cargar();
    } finally {
      setOcupado(null);
    }
  }

  return (
    <Hoja titulo="Abrir mesa" alCerrar={alCerrar}>
      <div className="flex flex-col gap-4">
        <p className="text-body text-ink-muted">Para un grupo que no va a escanear el código. Después agregas a cada persona.</p>
        <ErrorEnLaHoja mensaje={error} />
        {mesas === null ? (
          !error && (
            <p role="status" className="text-small text-ink-muted">
              Cargando las mesas…
            </p>
          )
        ) : (
          <ul className="grid grid-cols-4 gap-2" aria-label="Mesas">
            {mesas.map((m) => (
              <li key={m.idMesa}>
                {m.libre ? (
                  <button
                    type="button"
                    disabled={ocupado !== null}
                    onClick={() => void abrir(m)}
                    aria-label={`Abrir la mesa ${m.numero}`}
                    className="flex h-14 w-full items-center justify-center rounded-md bg-surface text-heading disabled:opacity-70"
                  >
                    {ocupado === m.idMesa ? "…" : m.numero}
                  </button>
                ) : m.pendientesDeAntes ? (
                  <button
                    type="button"
                    disabled={ocupado !== null}
                    onClick={() => void abrir(m)}
                    aria-label={`Revisar la mesa ${m.numero}: tiene pendientes de antes`}
                    className="flex h-14 w-full flex-col items-center justify-center rounded-md bg-surface disabled:opacity-70"
                  >
                    <span className="text-heading">{ocupado === m.idMesa ? "…" : m.numero}</span>
                    <span className="text-small">Revisar</span>
                  </button>
                ) : (
                  <span className="flex h-14 w-full flex-col items-center justify-center text-ink-muted">
                    <span className="text-heading">{m.numero}</span>
                    <span className="text-small">Abierta</span>
                  </span>
                )}
              </li>
            ))}
          </ul>
        )}
      </div>
    </Hoja>
  );
}

/**
 * "Agregar persona": alguien sin celular, con su nombre. Queda confirmada. El campo va abajo, junto al
 * pulgar, y después de agregar queda vacío y con el foco para la siguiente persona.
 */
export function HojaAgregarPersona({
  mesa,
  alCambiar,
  alCerrar,
}: {
  mesa: MesaPersonal;
  alCambiar: (mesa: MesaPersonal) => void;
  alCerrar: () => void;
}) {
  const [nombre, setNombre] = useState("");
  const [ocupado, setOcupado] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [agregada, setAgregada] = useState<string | null>(null);
  const campo = useRef<HTMLInputElement>(null);

  async function agregar(evento: React.FormEvent) {
    evento.preventDefault();
    if (nombre.trim() === "") {
      setError("Escribe el nombre.");
      campo.current?.focus();
      return;
    }
    setOcupado(true);
    setError(null);
    try {
      const nueva = await agregarPersona(mesa.idSesion, nombre);
      alCambiar(nueva);
      setAgregada(nueva.comensales.at(-1)?.nombre ?? nombre.trim());
      setNombre("");
    } catch (e) {
      setError(mensajeDe(e));
    } finally {
      setOcupado(false);
      campo.current?.focus();
    }
  }

  return (
    <Hoja
      titulo={`Agregar a la mesa ${mesa.numeroMesa}`}
      alCerrar={alCerrar}
      pie={
        <form onSubmit={agregar} className="flex flex-col gap-3" noValidate>
          <ErrorEnLaHoja mensaje={error} />
          <p aria-live="polite" className="text-small text-ink-muted">
            {agregada && `${agregada} está en la mesa.`}
          </p>
          <label htmlFor="nombre-persona" className="text-label">
            Nombre
          </label>
          <div className="flex gap-2">
            <input
              ref={campo}
              id="nombre-persona"
              value={nombre}
              onChange={(e) => setNombre(e.target.value)}
              maxLength={40}
              autoComplete="off"
              autoCapitalize="words"
              enterKeyHint="done"
              className="h-12 min-w-0 flex-1 rounded-md border border-line bg-surface px-4 text-body text-ink"
            />
            <button type="submit" disabled={ocupado} className="h-12 shrink-0 rounded-lg bg-ink px-4 text-label text-on-ink disabled:opacity-70">
              Agregar
            </button>
          </div>
        </form>
      }
    >
      {mesa.comensales.length === 0 ? (
        <p className="text-body text-ink-muted">Todavía no hay nadie. Escribe el nombre de cada persona.</p>
      ) : (
        <ul className="flex flex-col" aria-label="En la mesa">
          {mesa.comensales.map((c) => (
            <li key={c.id} className="flex items-center gap-3 border-b border-line py-3 last:border-b-0">
              <Avatar nombre={c.nombre} color={colorFijo(c.orden)} />
              <div className="flex min-w-0 flex-1 flex-col">
                <span className="truncate text-heading">{c.nombre}</span>
                <span className="text-small text-ink-muted">{estadoDePersona(c)}</span>
              </div>
              {c.confirmado && mesa.estado === "ABIERTA" && (
                <Link href={rutaPedir(mesa.idSesion, c.id)} className="flex h-11 shrink-0 items-center rounded-md bg-surface px-3 text-label">
                  Pedir
                </Link>
              )}
            </li>
          ))}
        </ul>
      )}
    </Hoja>
  );
}

/** "Sin celular", "Confirmado" o "Por confirmar", en la lista del mesero. */
export function estadoDePersona(c: { confirmado: boolean; sinCelular: boolean }): string {
  return c.sinCelular ? "Sin celular" : c.confirmado ? "Confirmado" : "Por confirmar";
}
