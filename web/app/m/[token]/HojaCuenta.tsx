"use client";

import { CircleAlert, CircleCheck, Clock, Copy, Info } from "lucide-react";
import { useCallback, useEffect, useId, useState } from "react";
import { Avatar, type ColorComensal } from "@/components/Avatar";
import { Hoja } from "@/components/Hoja";
import { ErrorApi } from "@/lib/api";
import {
  cuentaDeLaMesa,
  pagarPartes,
  pedirLaCuenta,
  RUTA_QR_COMENSAL,
  type CuentaComensal,
  type MetodoPago,
} from "@/lib/cuenta";
import {
  avisoDeMiParte,
  estadoDeParte,
  leerPesos,
  elegidasPendientes,
  montoDe,
  partesPendientes,
  propinaMaxima,
  propinaSugerida,
} from "@/lib/cuenta-logica";
import { formatearPesos } from "@/lib/formato";

type Props = {
  /** Cambia con cada actualización de la mesa (tiempo real): la cuenta se vuelve a pedir. */
  version: unknown;
  /** Si el mesero ya confirmó a esta persona: antes no pide la cuenta ni paga (el servidor responde SIN_CONFIRMAR). */
  confirmado: boolean;
  colorDe: (idComensal: number) => ColorComensal;
  alCerrar: () => void;
  /** El lugar terminó (401). */
  alTerminar: (error: ErrorApi) => void;
};

type Propina = "ninguna" | "sugerida" | "otra";

/** La cuenta de la mesa y el pago. Docs: docs/diseno, "La cuenta y el pago". */
export function HojaCuenta({ version, confirmado, colorDe, alCerrar, alTerminar }: Props) {
  const [cuenta, setCuenta] = useState<CuentaComensal | null>(null);
  const [paso, setPaso] = useState<"cuenta" | "pagar">("cuenta");
  const [error, setError] = useState<string | null>(null);
  const [ocupado, setOcupado] = useState(false);
  const [preguntandoCuenta, setPreguntandoCuenta] = useState(false);

  const cargar = useCallback(async () => {
    try {
      setCuenta(await cuentaDeLaMesa());
    } catch (e) {
      if (e instanceof ErrorApi && e.status === 401) alTerminar(e);
      else setError(e instanceof ErrorApi ? e.message : "No pudimos traer la cuenta.");
    }
  }, [alTerminar]);

  useEffect(() => {
    // Al abrir y con cada cambio de la mesa (pagos de otros, confirmaciones del mesero).
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void cargar();
  }, [cargar, version]);

  async function hacer(accion: () => Promise<CuentaComensal>) {
    setOcupado(true);
    setError(null);
    try {
      setCuenta(await accion());
      return true;
    } catch (e) {
      if (e instanceof ErrorApi && e.status === 401) {
        alTerminar(e);
        return false;
      }
      setError(e instanceof ErrorApi ? e.message : "No pudimos hacerlo. Intenta de nuevo.");
      // La cuenta cambió (alguien pagó o pidió): se trae la de ahora.
      if (e instanceof ErrorApi && e.status === 409) void cargar();
      return false;
    } finally {
      setOcupado(false);
    }
  }

  if (!cuenta) {
    return (
      <Hoja titulo="La cuenta" alCerrar={alCerrar}>
        <p role="status" className="text-small text-ink-muted">
          {error ?? "Cargando la cuenta…"}
        </p>
      </Hoja>
    );
  }

  if (paso === "pagar") {
    return (
      <Pagar
        cuenta={cuenta}
        ocupado={ocupado}
        error={error}
        alVolver={() => {
          setError(null);
          setPaso("cuenta");
        }}
        alPagar={async (solicitud) => {
          if (await hacer(() => pagarPartes(solicitud))) setPaso("cuenta");
          else setPaso("cuenta");
        }}
        alCerrar={alCerrar}
      />
    );
  }

  const yo = cuenta.partes.find((p) => p.yo);
  const aviso = avisoDeMiParte(cuenta);
  const pendientes = partesPendientes(cuenta);
  const yoPendiente = pendientes.some((p) => p.yo);
  const abierta = cuenta.estado === "ABIERTA";

  return (
    <Hoja
      titulo="La cuenta"
      alCerrar={alCerrar}
      pie={
        <div className="flex flex-col gap-3">
          {error && <Error texto={error} />}
          {!confirmado && <Nota icono="reloj">Cuando el mesero te confirme en la mesa, podrás pedir la cuenta y pagar.</Nota>}
          {confirmado && pendientes.length > 0 && (
            <button
              type="button"
              onClick={() => setPaso("pagar")}
              className={`h-14 rounded-lg px-4 text-label ${yoPendiente ? "bg-accent text-on-accent" : "bg-surface text-ink"}`}
            >
              {yoPendiente ? "Pagar mi parte" : "Pagar la parte de otros"}
            </button>
          )}
          {confirmado &&
            abierta &&
            (preguntandoCuenta ? (
              <div className="flex flex-col gap-3 rounded-md border border-line p-3">
                <p className="text-body">Nadie en la mesa podrá pedir más. El mesero puede reabrirla.</p>
                <div className="flex gap-2">
                  <button
                    type="button"
                    disabled={ocupado}
                    onClick={async () => {
                      await hacer(pedirLaCuenta);
                      setPreguntandoCuenta(false);
                    }}
                    className="h-11 rounded-md bg-surface px-3 text-label"
                  >
                    Sí, pedir la cuenta
                  </button>
                  <button type="button" onClick={() => setPreguntandoCuenta(false)} className="h-11 rounded-md px-3 text-label text-ink-muted">
                    No
                  </button>
                </div>
              </div>
            ) : (
              <button type="button" onClick={() => setPreguntandoCuenta(true)} className="h-12 rounded-lg bg-surface px-4 text-label">
                Pedir la cuenta
              </button>
            ))}
        </div>
      }
    >
      <div className="flex flex-col gap-6">
        {cuenta.demo && <Nota icono="info">Demo: ningún pago es real.</Nota>}
        {cuenta.estado === "CUENTA_PEDIDA" && <Nota icono="reloj">La cuenta está pedida: nadie en la mesa puede pedir más.</Nota>}
        {aviso && <Nota icono="listo">{aviso}</Nota>}

        {yo && yo.consumo > 0 && (
          <section aria-labelledby="tu-parte" className="flex flex-col gap-2">
            <h3 id="tu-parte" className="text-heading">
              Tu parte
            </h3>
            <ul className="flex flex-col gap-1 text-small">
              {yo.lineas.map((linea, i) => (
                <li key={i} className="flex justify-between gap-3">
                  <span>
                    {linea.cantidad} × {linea.producto}
                  </span>
                  <span className="shrink-0">{formatearPesos(linea.subtotal)}</span>
                </li>
              ))}
            </ul>
            <p className="flex justify-between border-t border-line pt-2 text-heading">
              <span>Total de tu parte</span>
              <span>{formatearPesos(yo.consumo)}</span>
            </p>
          </section>
        )}

        <section aria-labelledby="cuenta-mesa" className="flex flex-col gap-3">
          <h3 id="cuenta-mesa" className="text-heading">
            La mesa
          </h3>
          <ul className="flex flex-col gap-3">
            {cuenta.partes.map((p) => (
              <li key={p.idComensal} className="flex items-center gap-3">
                <Avatar nombre={p.nombre} color={colorDe(p.idComensal)} tamano="sm" />
                <div className="flex min-w-0 flex-1 flex-col">
                  <span className="truncate text-label">
                    {p.yo ? `${p.nombre} (tú)` : p.nombre}
                    {p.retirado && <span className="text-ink-muted"> (ya no está)</span>}
                  </span>
                  <span className="text-small text-ink-muted">{estadoDeParte(p)}</span>
                </div>
                <span className="shrink-0 text-label">{formatearPesos(p.consumo)}</span>
              </li>
            ))}
          </ul>
          <dl className="flex flex-col gap-1 border-t border-line pt-3 text-small">
            <Total nombre="Total de la mesa" valor={cuenta.totalMesa} fuerte />
            <Total nombre="Pagado" valor={cuenta.pagado} />
            {cuenta.porConfirmar > 0 && <Total nombre="Por confirmar" valor={cuenta.porConfirmar} />}
            <Total nombre="Falta" valor={cuenta.pendiente} />
          </dl>
        </section>
      </div>
    </Hoja>
  );
}

// -----------------------------------------------------------------------------------------------

/** Elegir partes, propina y cómo pagar. */
function Pagar({
  cuenta,
  ocupado,
  error,
  alVolver,
  alPagar,
  alCerrar,
}: {
  cuenta: CuentaComensal;
  ocupado: boolean;
  error: string | null;
  alVolver: () => void;
  alPagar: (solicitud: { comensales: number[]; montoVisto: number; propina: number; metodo: MetodoPago }) => void;
  alCerrar: () => void;
}) {
  const id = useId();
  const pendientes = partesPendientes(cuenta);
  const [elegidas, setElegidas] = useState<ReadonlySet<number>>(
    () => new Set(pendientes.filter((p) => p.yo).map((p) => p.idComensal)),
  );
  const [propina, setPropina] = useState<Propina>("ninguna");
  const [otra, setOtra] = useState("");
  const [metodo, setMetodo] = useState<"BREB" | "MESERO">(cuenta.breb || cuenta.demo ? "BREB" : "MESERO");

  const monto = montoDe(cuenta, elegidas);
  const sugerida = propinaSugerida(monto);
  const tope = propinaMaxima(monto);
  const valorOtra = leerPesos(otra);
  const valorPropina = propina === "ninguna" ? 0 : propina === "sugerida" ? sugerida : (valorOtra ?? 0);
  const errorPropina =
    propina === "otra" && otra !== "" && valorOtra === null
      ? "Escribe la propina en pesos, sin decimales."
      : propina === "otra" && valorOtra !== null && valorOtra > tope
        ? `La propina puede ser hasta ${formatearPesos(tope)}.`
        : null;
  const total = monto + valorPropina;
  const puedePagar = monto > 0 && !errorPropina && !ocupado;

  function cambiar(idComensal: number) {
    setElegidas((actual) => {
      const otro = new Set(actual);
      if (otro.has(idComensal)) otro.delete(idComensal);
      else otro.add(idComensal);
      return otro;
    });
  }

  return (
    <Hoja
      titulo="Pagar"
      alCerrar={alCerrar}
      pie={
        <div className="flex flex-col gap-3">
          {error && <Error texto={error} />}
          <p className="flex justify-between text-heading">
            <span>Total a pagar</span>
            <span>{formatearPesos(total)}</span>
          </p>
          <div className="flex gap-3">
            <button type="button" onClick={alVolver} className="h-14 shrink-0 rounded-lg bg-surface px-4 text-label">
              Volver
            </button>
            <button
              type="button"
              disabled={!puedePagar}
              onClick={() =>
                alPagar({
                  comensales: elegidasPendientes(cuenta, elegidas),
                  montoVisto: monto,
                  propina: valorPropina,
                  metodo: metodo === "BREB" ? "BREB" : "EFECTIVO",
                })
              }
              className="h-14 flex-1 rounded-lg bg-accent px-4 text-label text-on-accent disabled:opacity-60"
            >
              {metodo === "BREB" ? `Ya transferí ${formatearPesos(total)}` : "Pagaré con el mesero"}
            </button>
          </div>
        </div>
      }
    >
      <div className="flex flex-col gap-6">
        {cuenta.demo && <Nota icono="info">Demo: ningún pago es real.</Nota>}

        <fieldset className="flex flex-col gap-1">
          <legend className="mb-2 text-heading">¿Qué partes pagas?</legend>
          {pendientes.map((p) => (
            <label key={p.idComensal} className="flex min-h-11 items-center gap-3">
              <input
                type="checkbox"
                checked={elegidas.has(p.idComensal)}
                onChange={() => cambiar(p.idComensal)}
                className="size-6 shrink-0 accent-accent"
              />
              <span className="flex-1 text-body">
                {p.yo ? "Tu parte" : p.nombre}
                {p.retirado && <span className="text-ink-muted"> (ya no está)</span>}
              </span>
              <span className="text-label">{formatearPesos(p.consumo)}</span>
            </label>
          ))}
        </fieldset>

        <fieldset className="flex flex-col gap-1">
          <legend className="mb-2 text-heading">Propina</legend>
          <Opcion nombre={`${id}-propina`} marcada={propina === "ninguna"} alElegir={() => setPropina("ninguna")}>
            Sin propina
          </Opcion>
          <Opcion nombre={`${id}-propina`} marcada={propina === "sugerida"} alElegir={() => setPropina("sugerida")}>
            10 % sugerido ({formatearPesos(sugerida)})
          </Opcion>
          <Opcion nombre={`${id}-propina`} marcada={propina === "otra"} alElegir={() => setPropina("otra")}>
            Otro valor
          </Opcion>
          {propina === "otra" && (
            <div className="flex flex-col gap-1 pl-9">
              <input
                type="text"
                inputMode="numeric"
                autoComplete="off"
                aria-label="Propina en pesos"
                aria-describedby={errorPropina ? `${id}-error-propina` : undefined}
                aria-invalid={errorPropina ? true : undefined}
                placeholder="Ej.: 2000"
                value={otra}
                onChange={(e) => setOtra(e.target.value)}
                className="h-12 rounded-md border border-line bg-ground px-3 text-body"
              />
              {errorPropina && (
                <p id={`${id}-error-propina`} className="text-small text-danger">
                  {errorPropina}
                </p>
              )}
            </div>
          )}
        </fieldset>

        <fieldset className="flex flex-col gap-1">
          <legend className="mb-2 text-heading">Cómo pagas</legend>
          {(cuenta.breb || cuenta.demo) && (
            <Opcion nombre={`${id}-metodo`} marcada={metodo === "BREB"} alElegir={() => setMetodo("BREB")}>
              Bre-B
            </Opcion>
          )}
          <Opcion nombre={`${id}-metodo`} marcada={metodo === "MESERO"} alElegir={() => setMetodo("MESERO")}>
            Efectivo o datáfono con el mesero
          </Opcion>
        </fieldset>

        {metodo === "BREB" && <DatosBreb cuenta={cuenta} />}
      </div>
    </Hoja>
  );
}

/** La llave (con "Copiar"), el titular y el QR del negocio; en la demo, un ejemplo marcado. */
function DatosBreb({ cuenta }: { cuenta: CuentaComensal }) {
  const [copiada, setCopiada] = useState(false);
  if (!cuenta.breb) {
    return (
      <section className="flex flex-col gap-2 rounded-md border border-line p-4">
        <p className="text-small text-ink-muted">Demo: no es una llave real.</p>
        <p className="text-heading">@cafe-la-ceiba-demo</p>
        <p className="text-small text-ink-muted">Café La Ceiba (ejemplo)</p>
      </section>
    );
  }
  const { llave, titular, tieneQr } = cuenta.breb;
  return (
    <section className="flex flex-col gap-3 rounded-md border border-line p-4">
      {cuenta.demo && <p className="text-small text-ink-muted">Demo: no transfieras dinero real.</p>}
      {llave && (
        <div className="flex items-center gap-3">
          <div className="flex min-w-0 flex-1 flex-col">
            <span className="text-small text-ink-muted">Llave Bre-B</span>
            <span className="break-all text-heading">{llave}</span>
          </div>
          <button
            type="button"
            onClick={async () => {
              try {
                await navigator.clipboard.writeText(llave);
                setCopiada(true);
              } catch {
                setCopiada(false);
              }
            }}
            className="flex h-11 shrink-0 items-center gap-2 rounded-md bg-surface px-3 text-label"
          >
            <Copy size={18} strokeWidth={2} aria-hidden="true" />
            {copiada ? "Copiada" : "Copiar"}
          </button>
        </div>
      )}
      {titular && <p className="text-small text-ink-muted">A nombre de {titular}</p>}
      {tieneQr && (
        // La imagen la sube el negocio; next/image no aporta nada para un QR de 1 MB servido por la API.
        // eslint-disable-next-line @next/next/no-img-element
        <img src={RUTA_QR_COMENSAL} alt="Código QR de Bre-B del negocio" className="w-full max-w-60 self-center rounded-md" />
      )}
    </section>
  );
}

function Opcion({ nombre, marcada, alElegir, children }: { nombre: string; marcada: boolean; alElegir: () => void; children: React.ReactNode }) {
  return (
    <label className="flex min-h-11 items-center gap-3">
      <input type="radio" name={nombre} checked={marcada} onChange={alElegir} className="size-6 shrink-0 accent-accent" />
      <span className="text-body">{children}</span>
    </label>
  );
}

function Total({ nombre, valor, fuerte = false }: { nombre: string; valor: number; fuerte?: boolean }) {
  return (
    <div className={`flex justify-between ${fuerte ? "text-heading" : "text-ink-muted"}`}>
      <dt>{nombre}</dt>
      <dd>{formatearPesos(valor)}</dd>
    </div>
  );
}

function Nota({ icono, children }: { icono: "info" | "reloj" | "listo"; children: React.ReactNode }) {
  const Icono = icono === "info" ? Info : icono === "reloj" ? Clock : CircleCheck;
  return (
    <p className="flex items-start gap-3 text-body">
      <Icono size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0 text-ink-muted" />
      {children}
    </p>
  );
}

function Error({ texto }: { texto: string }) {
  return (
    <p role="alert" className="flex items-start gap-2 text-small text-danger">
      <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="shrink-0" />
      {texto}
    </p>
  );
}
