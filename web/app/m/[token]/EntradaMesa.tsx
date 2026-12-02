"use client";

import { CircleAlert, Clock, ReceiptText } from "lucide-react";
import { useCallback, useEffect, useId, useRef, useState, type FormEvent } from "react";
import { Avatar, colorRelativo } from "@/components/Avatar";
import { Logotipo } from "@/components/Logotipo";
import { ErrorApi, SIN_CONEXION } from "@/lib/api";
import { mensajeMesaNoDisponible } from "@/lib/mesa-errores";
import { miMesa, obtenerMesa, salirDeLaMesa, unirseALaMesa, type Mesa, type SesionComensal } from "@/lib/mesa";

type Estado =
  | { tipo: "cargando" }
  | { tipo: "sinConexion"; mensaje: string }
  | { tipo: "noEncontrada"; mensaje: string }
  | { tipo: "nombre"; mesa: Mesa }
  | { tipo: "dentro"; sesion: SesionComensal }
  | {
      tipo: "terminado";
      /** Para la cabecera: la mesa tal como se vio desde dentro. */
      mesa: Pick<Mesa, "numero" | "negocio"> | null;
      /** Para "Volver a entrar"; null si no se puede. */
      paraVolver: Mesa | null;
      mensaje: string;
    };

const CADA = 15_000;

/** Entrar a la mesa desde el QR: pedir el nombre, o recuperar el lugar si este navegador ya estaba en ella. */
export function EntradaMesa({ token }: { token: string }) {
  const [estado, setEstado] = useState<Estado>({ tipo: "cargando" });
  const mesaRef = useRef<Mesa | null>(null);

  const cargar = useCallback(async () => {
    let mesa: Mesa;
    try {
      mesa = await obtenerMesa(token);
    } catch (e) {
      const mensaje = mensajeMesaNoDisponible(e);
      setEstado(mensaje === SIN_CONEXION ? { tipo: "sinConexion", mensaje } : { tipo: "noEncontrada", mensaje });
      return;
    }
    mesaRef.current = mesa;
    try {
      const sesion = await miMesa();
      // La cookie es de este navegador: sirve solo si es de esta misma mesa.
      setEstado(sesion.mesa.id === mesa.id ? { tipo: "dentro", sesion } : { tipo: "nombre", mesa });
    } catch (e) {
      // Solo sin un lugar válido (401) se pide el nombre. Con otro error (por ejemplo, sin conexión)
      // pedirlo de nuevo crearía un segundo comensal para la misma persona.
      if (e instanceof ErrorApi && e.status === 401) {
        setEstado({ tipo: "nombre", mesa });
      } else {
        setEstado({ tipo: "sinConexion", mensaje: mensajeDe(e, SIN_CONEXION) });
      }
    }
  }, [token]);

  useEffect(() => {
    // Carga inicial al abrir el QR.
    void cargar();
  }, [cargar]);

  // Dentro de la mesa: se actualiza cada 15 s (el tiempo real llega en el bloque 6).
  const dentro = estado.tipo === "dentro";
  useEffect(() => {
    if (!dentro) return;
    const intervalo = window.setInterval(async () => {
      try {
        const sesion = await miMesa();
        setEstado({ tipo: "dentro", sesion });
      } catch (e) {
        if (e instanceof ErrorApi && e.status === 401) {
          const mesa = mesaRef.current;
          setEstado((anterior) => ({
            tipo: "terminado",
            mesa: anterior.tipo === "dentro" ? { numero: anterior.sesion.mesa.numero, negocio: anterior.sesion.negocio } : mesa,
            paraVolver: e.codigo !== "MESA_CERRADA" ? mesa : null,
            mensaje: e.message,
          }));
        }
      }
    }, CADA);
    return () => window.clearInterval(intervalo);
  }, [dentro]);

  switch (estado.tipo) {
    case "cargando":
      return (
        <main className="flex flex-1 items-center justify-center px-5 py-6">
          <p className="text-small text-ink-muted" role="status">
            Cargando…
          </p>
        </main>
      );
    case "sinConexion":
      return (
        <Pantalla>
          <Logotipo />
          <p role="alert" className="flex items-start gap-3 text-body text-danger">
            <CircleAlert size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
            {estado.mensaje}
          </p>
          <button
            type="button"
            onClick={() => {
              setEstado({ tipo: "cargando" });
              void cargar();
            }}
            className="h-14 w-full rounded-lg bg-surface px-4 text-label text-ink"
          >
            Reintentar
          </button>
        </Pantalla>
      );
    case "noEncontrada":
      return (
        <Pantalla>
          <Logotipo />
          <p role="alert" className="flex items-start gap-3 text-body text-danger">
            <CircleAlert size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
            {estado.mensaje}
          </p>
        </Pantalla>
      );
    case "nombre":
      return <PedirNombre mesa={estado.mesa} token={token} alEntrar={(sesion) => setEstado({ tipo: "dentro", sesion })} />;
    case "dentro":
      return (
        <EnLaMesa
          sesion={estado.sesion}
          alSalir={async () => {
            await salirDeLaMesa().catch(() => undefined);
            if (mesaRef.current) setEstado({ tipo: "nombre", mesa: mesaRef.current });
          }}
        />
      );
    case "terminado":
      return (
        <Pantalla tema={estado.mesa?.negocio.tema}>
          <Encabezado mesa={estado.mesa} />
          <div className="flex flex-1 flex-col justify-center gap-6">
            <p role="status" className="text-title">
              {estado.mensaje}
            </p>
            {estado.paraVolver && (
              <button
                type="button"
                onClick={() => estado.paraVolver && setEstado({ tipo: "nombre", mesa: estado.paraVolver })}
                className="h-14 w-full rounded-lg bg-surface px-4 text-label text-ink"
              >
                Volver a entrar
              </button>
            )}
          </div>
        </Pantalla>
      );
  }
}

function PedirNombre({ mesa, token, alEntrar }: { mesa: Mesa; token: string; alEntrar: (s: SesionComensal) => void }) {
  const id = useId();
  const [nombre, setNombre] = useState("");
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function entrar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault();
    if (!nombre.trim()) {
      setError("Escribe tu nombre.");
      return;
    }
    setError(null);
    setEnviando(true);
    try {
      alEntrar(await unirseALaMesa(token, nombre.trim()));
    } catch (e) {
      setEnviando(false);
      setError(mensajeDe(e, "No pudimos entrar a la mesa. Intenta de nuevo."));
    }
  }

  return (
    <Pantalla tema={mesa.negocio.tema}>
      <Encabezado mesa={mesa} />
      <form onSubmit={entrar} noValidate className="flex flex-1 flex-col justify-between gap-6">
        <div className="flex flex-col gap-6">
          <div className="flex flex-col gap-2">
            <label htmlFor={`${id}-nombre`} className="text-display">
              ¿Cómo te llamas?
            </label>
            <p className="text-body text-ink-muted">Así te verán los demás en la mesa.</p>
          </div>
          <div className="flex flex-col gap-2">
            <input
              id={`${id}-nombre`}
              value={nombre}
              onChange={(e) => setNombre(e.target.value)}
              maxLength={40}
              placeholder="Tu nombre"
              autoComplete="given-name"
              autoCapitalize="words"
              enterKeyHint="go"
              aria-invalid={Boolean(error)}
              aria-describedby={error ? `${id}-error` : undefined}
              className="h-12 w-full rounded-md border border-line bg-surface px-4 text-body text-ink"
            />
            {error && (
              <p id={`${id}-error`} role="alert" className="flex items-center gap-2 text-small text-danger">
                <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="shrink-0" />
                {error}
              </p>
            )}
          </div>
          {mesa.cuentaPedida && (
            <Aviso icono="cuenta">La cuenta de esta mesa ya se pidió. Puedes entrar para ver tu parte.</Aviso>
          )}
        </div>
        <button
          type="submit"
          disabled={enviando}
          className="h-14 w-full rounded-lg bg-accent px-4 text-label text-on-accent disabled:opacity-70"
        >
          {enviando ? "Entrando…" : "Entrar a la mesa"}
        </button>
      </form>
    </Pantalla>
  );
}

function EnLaMesa({ sesion, alSalir }: { sesion: SesionComensal; alSalir: () => void }) {
  const otros = sesion.comensales.filter((c) => c.id !== sesion.yo.id);
  return (
    <Pantalla tema={sesion.negocio.tema}>
      <Encabezado mesa={{ numero: sesion.mesa.numero, negocio: sesion.negocio }} />
      <section className="flex flex-col gap-4" aria-labelledby="quienes">
        <h1 id="quienes" className="text-display">
          ¿Qué pide el parche?
        </h1>
        <ul className="flex flex-wrap gap-4">
          <Persona nombre={sesion.yo.nombre} esYo posicion={0} />
          {otros.map((c, i) => (
            <Persona key={c.id} nombre={c.nombre} posicion={i} />
          ))}
        </ul>
      </section>

      <div className="flex flex-1 flex-col gap-4">
        {sesion.estado === "CUENTA_PEDIDA" ? (
          <Aviso icono="cuenta">La cuenta ya se pidió. Si quieren pedir algo más, llama al mesero.</Aviso>
        ) : (
          !sesion.yo.confirmado && (
            <Aviso icono="espera">
              Tu primer pedido llegará a la cocina cuando el mesero confirme que estás en la mesa.
            </Aviso>
          )
        )}
        <p className="text-body text-ink-muted">Aquí vas a ver el menú para pedir.</p>
      </div>

      <button type="button" onClick={alSalir} className="h-12 self-start rounded-md px-1 text-label text-ink-muted underline">
        No soy {sesion.yo.nombre}
      </button>
    </Pantalla>
  );
}

function Persona({ nombre, esYo = false, posicion }: { nombre: string; esYo?: boolean; posicion: number }) {
  return (
    <li className="flex w-16 flex-col items-center gap-1 text-center">
      <Avatar nombre={nombre} esYo={esYo} color={colorRelativo(esYo, posicion)} />
      <span className="w-full truncate text-small text-ink-muted">{esYo ? `${nombre} (tú)` : nombre}</span>
    </li>
  );
}

function Encabezado({ mesa }: { mesa: Pick<Mesa, "numero" | "negocio"> | null }) {
  return (
    <header className="flex items-start justify-between gap-3">
      <Logotipo />
      {mesa && (
        <div className="flex flex-col items-end gap-1 text-right text-small text-ink-muted">
          <span>
            {mesa.negocio.nombre}, mesa {mesa.numero}
          </span>
          {mesa.negocio.demo && <span>Demo</span>}
        </div>
      )}
    </header>
  );
}

function Aviso({ icono, children }: { icono: "espera" | "cuenta"; children: React.ReactNode }) {
  const Icono = icono === "espera" ? Clock : ReceiptText;
  return (
    <p className="flex items-start gap-3 text-body text-ink">
      <Icono size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0 text-ink-muted" />
      {children}
    </p>
  );
}

function Pantalla({ tema, children }: { tema?: string; children: React.ReactNode }) {
  return (
    <div data-theme={tema} className="flex flex-1 flex-col bg-ground text-ink">
      <main className="mx-auto flex w-full max-w-[390px] flex-1 flex-col gap-6 px-5 py-6">{children}</main>
    </div>
  );
}

function mensajeDe(e: unknown, porDefecto: string): string {
  return e instanceof ErrorApi ? e.message : porDefecto;
}
