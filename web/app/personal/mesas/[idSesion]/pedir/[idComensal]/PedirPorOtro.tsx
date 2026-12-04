"use client";

import { ArrowLeft, CircleAlert, CircleCheck, Minus, Plus, ReceiptText } from "lucide-react";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { RELLENO, colorFijo, type ColorComensal } from "@/components/Avatar";
import { Hoja } from "@/components/Hoja";
import { Logotipo } from "@/components/Logotipo";
import { NotaItem } from "@/components/NotaItem";
import { Categorias } from "@/components/menu/Categorias";
import { ErrorApi } from "@/lib/api";
import { formatearPesos } from "@/lib/formato";
import { primerNombre } from "@/lib/llamado-logica";
import { mesasAbiertas, type MesaPersonal } from "@/lib/mesa";
import { menuDelMesero, pedirPor } from "@/lib/mesero";
import {
  MAXIMO_POR_PRODUCTO,
  agotadosDe,
  cantidadDe,
  fijar,
  lineasDelArmado,
  nombreDeNuevaParte,
  paraEnviar,
  sumar,
  totalDe,
  type Armado,
  type LineaArmada,
} from "@/lib/mesero-logica";
import type { MenuComensal, ProductoMenu } from "@/lib/pedidos";
import { RUTA_INGRESO, usuarioActual, type UsuarioSesion } from "@/lib/sesion";

const RUTA_MESAS = "/personal/mesas";

type Carga =
  | { tipo: "cargando" }
  | { tipo: "error"; mensaje: string }
  | { tipo: "listo"; usuario: UsuarioSesion; mesa: MesaPersonal; menu: MenuComensal };

type HojaAbierta = { tipo: "producto"; producto: ProductoMenu } | { tipo: "revisar" } | null;

/**
 * "Pedir para Doña Marta": el mesero arma el pedido de una persona de la mesa con el mismo menú, lo
 * revisa y lo envía a la cocina. Para quien no tiene celular, o para quien prefiere pedirle al mesero.
 * Docs: docs/diseno, "Modo mesero".
 */
export function PedirPorOtro({ idSesion, idComensal }: { idSesion: number; idComensal: number }) {
  const [carga, setCarga] = useState<Carga>({ tipo: "cargando" });
  const [armado, setArmado] = useState<Armado>({});
  const [hoja, setHoja] = useState<HojaAbierta>(null);
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // El servidor dijo que su parte ya está paga (alguien pagó mientras se armaba el pedido).
  const [partePagaAhora, setPartePagaAhora] = useState(false);
  // A nombre de quién quedó el último pedido enviado.
  const [enviado, setEnviado] = useState<string | null>(null);

  const cargar = useCallback(async () => {
    try {
      const [usuario, mesas, menu] = await Promise.all([usuarioActual(), mesasAbiertas(), menuDelMesero()]);
      const mesa = mesas.find((m) => m.idSesion === idSesion);
      setCarga(mesa ? { tipo: "listo", usuario, mesa, menu } : { tipo: "error", mensaje: "Esta mesa ya no está abierta." });
    } catch (e) {
      if (e instanceof ErrorApi && e.status === 401) {
        window.location.replace(`${RUTA_INGRESO}?siguiente=${encodeURIComponent(window.location.pathname)}`);
      } else {
        setCarga({
          tipo: "error",
          mensaje:
            e instanceof ErrorApi && e.status === 403
              ? "Esta pantalla es para meseros y dueños."
              : e instanceof ErrorApi
                ? e.message
                : "No pudimos cargar el menú.",
        });
      }
    }
  }, [idSesion]);

  useEffect(() => {
    // Trae la mesa y el menú al entrar; el estado cambia cuando llega la respuesta.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void cargar();
    // Next guarda el estado de la página al salir de ella (cacheComponents) y lo devuelve al volver. Al salir,
    // el pedido empieza de cero: que no reaparezca "Listo…" ni un pedido a medias de hace rato.
    return () => {
      setArmado({});
      setHoja(null);
      setError(null);
      setPartePagaAhora(false);
      setEnviado(null);
    };
  }, [cargar]);

  if (carga.tipo === "cargando") {
    return (
      <main className="flex flex-1 items-center justify-center px-5 py-6">
        <p className="text-small text-ink-muted" role="status">
          Cargando el menú…
        </p>
      </main>
    );
  }

  const persona = carga.tipo === "listo" ? carga.mesa.comensales.find((c) => c.id === idComensal) : undefined;
  if (carga.tipo === "error" || !persona || !persona.confirmado) {
    const mensaje =
      carga.tipo === "error"
        ? carga.mensaje
        : !persona
          ? "Esa persona ya no está en la mesa."
          : `Confirma a ${persona.nombre} para pedir por ella.`;
    return (
      <main className="flex flex-1 flex-col items-start justify-center gap-4 px-5 py-6">
        <p role="alert" className="flex items-start gap-3 text-body text-danger">
          <CircleAlert size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
          {mensaje}
        </p>
        <Link href={RUTA_MESAS} className="flex h-12 items-center rounded-lg bg-ink px-4 text-label text-on-ink">
          Volver a las mesas
        </Link>
      </main>
    );
  }

  const { usuario, mesa, menu } = carga;
  const color = colorFijo(persona.orden);
  const lineas = lineasDelArmado(armado, menu);
  const cantidad = cantidadDe(lineas);
  const total = totalDe(lineas);
  const parte = mesa.cuenta.partes.find((p) => p.idComensal === idComensal);
  // Su parte ya está paga (o por confirmar): lo nuevo va como una parte aparte, "Ana (2)".
  const nuevaParte = partePagaAhora || (parte !== undefined && parte.estado !== "SIN_PAGAR");
  const nombreParte = nombreDeNuevaParte(
    persona.nombre,
    mesa.comensales.map((c) => c.nombre),
  );

  async function enviar() {
    setEnviando(true);
    setError(null);
    try {
      const nueva = await pedirPor(idSesion, idComensal, paraEnviar(lineas), nuevaParte);
      // Como parte aparte, el pedido quedó a nombre de la persona nueva: la última que llegó a la mesa.
      const aNombreDe = nuevaParte
        ? nueva.comensales.reduce((ultima, c) => (c.id > ultima.id ? c : ultima)).nombre
        : persona!.nombre;
      setCarga((c) => (c.tipo === "listo" ? { ...c, mesa: nueva } : c));
      setArmado({});
      setHoja(null);
      setPartePagaAhora(false);
      setEnviado(aNombreDe);
      window.scrollTo(0, 0);
    } catch (e) {
      setError(e instanceof ErrorApi ? e.message : "No pudimos enviarlo. Intenta de nuevo.");
      if (e instanceof ErrorApi && e.codigo === "PARTE_PAGADA") setPartePagaAhora(true);
      // Un producto agotado, la cuenta pedida o la mesa cerrada: se trae todo como está ahora.
      if (e instanceof ErrorApi && (e.status === 409 || e.status === 404)) void cargar();
    } finally {
      setEnviando(false);
    }
  }

  if (enviado) {
    return (
      <div data-theme={usuario.negocio.tema} className="flex flex-1 flex-col bg-ground text-ink">
        <main className="mx-auto flex w-full max-w-[480px] flex-1 flex-col justify-center gap-6 px-5 py-6">
          <p role="status" className="flex items-start gap-3 text-title">
            <CircleCheck size={28} strokeWidth={2} aria-hidden="true" className="mt-1 shrink-0" />
            Listo. El pedido de {enviado} va para la cocina.
          </p>
          <div className="flex flex-col gap-3">
            <Link href={RUTA_MESAS} className="flex h-14 items-center justify-center rounded-lg bg-ink px-4 text-label text-on-ink">
              Volver a las mesas
            </Link>
            <button type="button" onClick={() => setEnviado(null)} className="h-14 rounded-lg bg-surface px-4 text-label">
              Pedir algo más para {persona.nombre}
            </button>
          </div>
        </main>
      </div>
    );
  }

  return (
    <div data-theme={usuario.negocio.tema} className="flex flex-1 flex-col bg-ground text-ink">
      <div aria-hidden="true" className="pointer-events-none fixed inset-x-0 top-0 z-20 h-[env(safe-area-inset-top,0px)] bg-ground" />
      <div className="mx-auto flex w-full max-w-[480px] flex-1 flex-col pb-36">
        <header className="flex items-center justify-between gap-3 px-5 pt-3">
          <Link href={RUTA_MESAS} aria-label="Volver a las mesas" className="flex size-11 items-center justify-center rounded-md bg-surface">
            <ArrowLeft size={20} strokeWidth={2} aria-hidden="true" />
          </Link>
          <div className="flex items-center gap-3">
            {usuario.negocio.demo && <span className="text-small text-ink-muted">Demo</span>}
            <Logotipo />
          </div>
        </header>

        <section className="flex flex-col gap-2 px-5 pt-4" aria-labelledby="pedir-para">
          <h1 id="pedir-para" className="text-title">
            Pedir para {persona.nombre}
          </h1>
          <p className="text-small text-ink-muted">Mesa {mesa.numeroMesa}</p>
          {nuevaParte && (
            <p className="flex items-start gap-3 text-body">
              <ReceiptText size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0 text-ink-muted" />
              La parte de {persona.nombre} ya está paga. Lo que pidas irá a una parte aparte: {nombreParte}.
            </p>
          )}
        </section>

        <Categorias menu={menu}>
          {(categoria) => (
            <ul className="flex flex-col">
              {categoria.productos.map((producto) => (
                <FilaDelMesero
                  key={producto.id}
                  producto={producto}
                  linea={armado[producto.id]}
                  color={color}
                  alSumar={(delta) => setArmado((a) => sumar(a, producto.id, delta))}
                  alAbrir={() => setHoja({ tipo: "producto", producto })}
                />
              ))}
            </ul>
          )}
        </Categorias>
      </div>

      <footer className="fixed inset-x-0 bottom-0 z-20 border-t border-line bg-ground pt-4 pb-segura">
        <div className="mx-auto flex w-full max-w-[480px] flex-col gap-3 px-5">
          {cantidad === 0 ? (
            <p className="flex h-14 items-center text-body text-ink-muted">Toca + en lo que pide {primerNombre(persona.nombre)}.</p>
          ) : (
            // La única acción principal de la página (docs/diseno, "Modo mesero"): nada se envía sin revisar.
            <button
              type="button"
              onClick={() => {
                setError(null);
                setHoja({ tipo: "revisar" });
              }}
              className="flex h-14 w-full items-center justify-between rounded-lg bg-accent px-4 text-label text-on-accent"
            >
              <span>Revisar el pedido ({cantidad})</span>
              <span>{formatearPesos(total)}</span>
            </button>
          )}
        </div>
      </footer>

      {hoja?.tipo === "producto" && (
        <HojaProducto
          producto={hoja.producto}
          linea={armado[hoja.producto.id]}
          color={color}
          alCerrar={() => setHoja(null)}
          alGuardar={(cantidadNueva, nota) => {
            setArmado((a) => fijar(a, hoja.producto.id, cantidadNueva, nota));
            setHoja(null);
          }}
        />
      )}

      {hoja?.tipo === "revisar" && (
        <HojaRevisar
          lineas={lineas}
          total={total}
          aNombreDe={nuevaParte ? nombreParte : null}
          enviando={enviando}
          error={error}
          alQuitar={(idProducto) => setArmado((a) => fijar(a, idProducto, 0, ""))}
          alEnviar={() => void enviar()}
          alCerrar={() => setHoja(null)}
        />
      )}
    </div>
  );
}

// -----------------------------------------------------------------------------------------------

/** "− 2 +" con la cantidad en el color de la persona; sin cantidad, solo "+". Botones de 48 px. */
function Cantidad({
  nombre,
  cantidad,
  color,
  disponible,
  alSumar,
}: {
  nombre: string;
  cantidad: number;
  color: ColorComensal;
  disponible: boolean;
  alSumar: (delta: number) => void;
}) {
  if (cantidad === 0) {
    return (
      <button
        type="button"
        onClick={() => alSumar(1)}
        aria-label={`Agregar ${nombre}`}
        className="flex size-12 shrink-0 items-center justify-center rounded-md bg-surface text-ink"
      >
        <Plus size={20} strokeWidth={2} aria-hidden="true" />
      </button>
    );
  }
  return (
    <div className="flex shrink-0 items-center gap-1" role="group" aria-label={`${nombre}: ${cantidad}`}>
      <button
        type="button"
        onClick={() => alSumar(-1)}
        aria-label={`Uno menos de ${nombre}`}
        className="flex size-12 items-center justify-center rounded-md bg-surface text-ink"
      >
        <Minus size={20} strokeWidth={2} aria-hidden="true" />
      </button>
      <span aria-hidden="true" className={`flex size-12 items-center justify-center rounded-md text-heading text-on-accent ${RELLENO[color]}`}>
        {cantidad}
      </span>
      <button
        type="button"
        onClick={() => alSumar(1)}
        disabled={!disponible || cantidad >= MAXIMO_POR_PRODUCTO}
        aria-label={`Uno más de ${nombre}`}
        className="flex size-12 items-center justify-center rounded-md bg-surface text-ink disabled:opacity-60"
      >
        <Plus size={20} strokeWidth={2} aria-hidden="true" />
      </button>
    </div>
  );
}

function FilaDelMesero({
  producto,
  linea,
  color,
  alSumar,
  alAbrir,
}: {
  producto: ProductoMenu;
  linea: Armado[number] | undefined;
  color: ColorComensal;
  alSumar: (delta: number) => void;
  alAbrir: () => void;
}) {
  const cantidad = linea?.cantidad ?? 0;
  return (
    <li className="flex items-center gap-3 border-b border-line py-3 last:border-b-0">
      <button
        type="button"
        onClick={alAbrir}
        disabled={!producto.disponible}
        className="flex min-h-12 min-w-0 flex-1 flex-col items-start justify-center gap-1 text-left"
      >
        <span className={`text-heading ${producto.disponible ? "" : "text-ink-muted"}`}>{producto.nombre}</span>
        <span className="text-small text-ink-muted">{producto.disponible ? formatearPesos(producto.precio) : "Agotado"}</span>
        <NotaItem nota={linea?.nota} />
      </button>
      {(producto.disponible || cantidad > 0) && (
        <Cantidad nombre={producto.nombre} cantidad={cantidad} color={color} disponible={producto.disponible} alSumar={alSumar} />
      )}
    </li>
  );
}

/** La hoja corta de un producto: la cantidad y la nota ("Sin azúcar"). */
function HojaProducto({
  producto,
  linea,
  color,
  alCerrar,
  alGuardar,
}: {
  producto: ProductoMenu;
  linea: Armado[number] | undefined;
  color: ColorComensal;
  alCerrar: () => void;
  alGuardar: (cantidad: number, nota: string) => void;
}) {
  const [cantidad, setCantidad] = useState(linea?.cantidad ?? 1);
  const [nota, setNota] = useState(linea?.nota ?? "");
  return (
    <Hoja
      titulo={producto.nombre}
      alCerrar={alCerrar}
      pie={
        <button
          type="button"
          onClick={() => alGuardar(cantidad, nota)}
          className="flex h-14 w-full items-center justify-between rounded-lg bg-ink px-4 text-label text-on-ink"
        >
          <span>{cantidad === 0 ? "Quitar del pedido" : "Listo"}</span>
          {cantidad > 0 && <span>{formatearPesos(producto.precio * cantidad)}</span>}
        </button>
      }
    >
      <div className="flex flex-col gap-4">
        {producto.descripcion && <p className="text-body text-ink-muted">{producto.descripcion}</p>}
        <div className="flex items-center justify-between gap-3">
          <span className="text-body">{formatearPesos(producto.precio)}</span>
          <Cantidad
            nombre={producto.nombre}
            cantidad={cantidad}
            color={color}
            disponible={producto.disponible}
            alSumar={(delta) => setCantidad((c) => Math.min(MAXIMO_POR_PRODUCTO, Math.max(0, c + delta)))}
          />
        </div>
        <label htmlFor="nota-producto" className="text-label">
          Nota <span className="text-ink-muted">(opcional)</span>
        </label>
        <textarea
          id="nota-producto"
          value={nota}
          onChange={(e) => setNota(e.target.value)}
          maxLength={140}
          rows={2}
          placeholder="Sin azúcar, bien caliente…"
          className="rounded-md border border-line bg-surface px-4 py-3 text-body text-ink"
        />
      </div>
    </Hoja>
  );
}

/** "Revisar el pedido": cada línea, el total y "Enviar a la cocina". Los errores van aquí, encima del botón. */
function HojaRevisar({
  lineas,
  total,
  aNombreDe,
  enviando,
  error,
  alQuitar,
  alEnviar,
  alCerrar,
}: {
  lineas: LineaArmada[];
  total: number;
  /** Si va como parte aparte, el nombre de esa parte ("Ana (2)"). */
  aNombreDe: string | null;
  enviando: boolean;
  error: string | null;
  alQuitar: (idProducto: number) => void;
  alEnviar: () => void;
  alCerrar: () => void;
}) {
  const agotados = agotadosDe(lineas);
  return (
    <Hoja
      titulo="Revisar el pedido"
      alCerrar={alCerrar}
      pie={
        <div className="flex flex-col gap-3">
          {error && (
            <p role="alert" className="flex items-start gap-2 text-small text-danger">
              <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
              {error}
            </p>
          )}
          {aNombreDe && <p className="text-small text-ink-muted">Va a nombre de {aNombreDe}, una parte aparte.</p>}
          <button
            type="button"
            disabled={enviando || agotados.length > 0 || lineas.length === 0}
            onClick={alEnviar}
            className="flex h-14 w-full items-center justify-between rounded-lg bg-accent px-4 text-label text-on-accent disabled:opacity-70"
          >
            <span>{enviando ? "Enviando…" : "Enviar a la cocina"}</span>
            <span>{formatearPesos(total)}</span>
          </button>
        </div>
      }
    >
      {lineas.length === 0 ? (
        <p className="text-body text-ink-muted">El pedido está vacío.</p>
      ) : (
        <div className="flex flex-col gap-4">
          <ul className="flex flex-col">
            {lineas.map((l) => (
              <li key={l.producto.id} className="flex flex-col gap-2 border-b border-line py-3 last:border-b-0">
                <div className="flex items-start justify-between gap-3">
                  <div className="flex min-w-0 flex-col gap-1">
                    <span className="text-heading">
                      {l.cantidad} × {l.producto.nombre}
                    </span>
                    <NotaItem nota={l.nota} />
                  </div>
                  <span className="text-label">{formatearPesos(l.subtotal)}</span>
                </div>
                {!l.producto.disponible && (
                  <div className="flex items-center justify-between gap-3">
                    <p className="flex items-center gap-2 text-small text-danger">
                      <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="shrink-0" />
                      Se agotó. Quítalo para poder enviar.
                    </p>
                    <button
                      type="button"
                      onClick={() => alQuitar(l.producto.id)}
                      className="h-11 shrink-0 rounded-md bg-surface px-3 text-label"
                    >
                      Quitar
                    </button>
                  </div>
                )}
              </li>
            ))}
          </ul>
          <p className="flex items-baseline justify-between text-heading">
            <span>Total</span>
            <span>{formatearPesos(total)}</span>
          </p>
        </div>
      )}
    </Hoja>
  );
}
