"use client";

import { ArrowLeft, CircleAlert, CircleCheck, Info } from "lucide-react";
import Link from "next/link";
import { useCallback, useEffect, useId, useState, type FormEvent } from "react";
import { Logotipo } from "@/components/Logotipo";
import { ErrorApi } from "@/lib/api";
import { borrarQr, guardarBreb, pagosDelNegocio, RUTA_QR_NEGOCIO, subirQr, type PagosNegocio } from "@/lib/cuenta";
import { RUTA_INGRESO, RUTA_INICIO, usuarioActual, type UsuarioSesion } from "@/lib/sesion";

const UN_MB = 1024 * 1024;
const TIPOS = ["image/png", "image/jpeg", "image/webp"];

type Estado =
  | { tipo: "cargando" }
  | { tipo: "sinPermiso" }
  | { tipo: "error"; mensaje: string }
  | { tipo: "listo"; usuario: UsuarioSesion; pagos: PagosNegocio };

/** Cómo cobra el negocio por Bre-B: la llave, el titular y el QR que dio el banco. Solo el dueño. */
export function PagosNegocioPagina() {
  const id = useId();
  const [estado, setEstado] = useState<Estado>({ tipo: "cargando" });
  const [llave, setLlave] = useState("");
  const [titular, setTitular] = useState("");
  const [mensaje, setMensaje] = useState<{ texto: string; error: boolean } | null>(null);
  const [ocupado, setOcupado] = useState(false);

  const cargar = useCallback(async () => {
    try {
      const usuario = await usuarioActual();
      if (usuario.rol !== "DUENO") {
        setEstado({ tipo: "sinPermiso" });
        return;
      }
      const pagos = await pagosDelNegocio();
      setEstado({ tipo: "listo", usuario, pagos });
      setLlave(pagos.llave ?? "");
      setTitular(pagos.titular ?? "");
    } catch (e) {
      if (e instanceof ErrorApi && e.status === 401) window.location.replace(`${RUTA_INGRESO}?siguiente=/personal/pagos`);
      else if (e instanceof ErrorApi && e.status === 403) setEstado({ tipo: "sinPermiso" });
      else setEstado({ tipo: "error", mensaje: e instanceof ErrorApi ? e.message : "No pudimos cargar los datos de pago." });
    }
  }, []);

  useEffect(() => {
    // Carga inicial desde la API: los setState ocurren después del await.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void cargar();
  }, [cargar]);

  async function hacer(accion: () => Promise<PagosNegocio>, exito: string) {
    setOcupado(true);
    setMensaje(null);
    try {
      const pagos = await accion();
      setEstado((e) => (e.tipo === "listo" ? { ...e, pagos } : e));
      setMensaje({ texto: exito, error: false });
    } catch (e) {
      setMensaje({ texto: e instanceof ErrorApi ? e.message : "No pudimos guardarlo. Intenta de nuevo.", error: true });
    } finally {
      setOcupado(false);
    }
  }

  function alGuardar(evento: FormEvent) {
    evento.preventDefault();
    void hacer(() => guardarBreb(llave, titular), "Guardamos la llave.");
  }

  function alElegirArchivo(archivo: File | undefined) {
    if (!archivo) return;
    // El servidor valida igual (por los bytes, no por el nombre); esto solo avisa antes de subir.
    if (!TIPOS.includes(archivo.type)) {
      setMensaje({ texto: "La imagen tiene que ser PNG, JPEG o WebP.", error: true });
      return;
    }
    if (archivo.size > UN_MB) {
      setMensaje({ texto: "La imagen no puede pesar más de 1 MB.", error: true });
      return;
    }
    void hacer(() => subirQr(archivo), "Guardamos el QR.");
  }

  if (estado.tipo === "cargando") {
    return (
      <main className="flex flex-1 items-center justify-center px-5 py-6">
        <p className="text-small text-ink-muted" role="status">
          Cargando…
        </p>
      </main>
    );
  }
  if (estado.tipo === "sinPermiso" || estado.tipo === "error") {
    return (
      <main className="flex flex-1 flex-col items-start justify-center gap-4 px-5 py-6">
        <p role="alert" className="flex items-start gap-3 text-body text-danger">
          <CircleAlert size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
          {estado.tipo === "sinPermiso" ? "Esta pantalla es para el dueño del negocio." : estado.mensaje}
        </p>
        <Link href={RUTA_INICIO} className="flex h-12 items-center rounded-md bg-surface px-4 text-label">
          Volver al inicio
        </Link>
      </main>
    );
  }

  const { usuario, pagos } = estado;
  return (
    <div data-theme={usuario.negocio.tema} className="flex flex-1 flex-col bg-ground text-ink">
      <header className="flex items-center gap-4 px-5 pt-6">
        <Link href={RUTA_INICIO} aria-label="Volver al inicio" className="flex size-11 items-center justify-center rounded-md bg-surface">
          <ArrowLeft size={20} strokeWidth={2} aria-hidden="true" />
        </Link>
        <Logotipo />
      </header>

      <main className="mx-auto flex w-full max-w-xl flex-1 flex-col gap-8 px-5 py-6">
        <div className="flex flex-col gap-2">
          <h1 className="text-title">Bre-B</h1>
          <p className="text-body text-ink-muted">
            Lo que ven tus clientes al pagar su parte. Parche no mueve dinero: cada transferencia llega directo a tu cuenta, y el
            mesero confirma que la recibió.
          </p>
          {pagos.demo && (
            <p className="flex items-start gap-3 text-small">
              <Info size={18} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0 text-ink-muted" />
              {usuario.negocio.nombre} es un negocio demo: lo que guardes aquí es solo para probar. No pongas una llave real.
            </p>
          )}
        </div>

        <form onSubmit={alGuardar} className="flex flex-col gap-4">
          <h2 className="text-heading">Llave</h2>
          <label htmlFor={`${id}-llave`} className="flex flex-col gap-2 text-label">
            Llave de Bre-B
            <input
              id={`${id}-llave`}
              value={llave}
              maxLength={100}
              onChange={(e) => setLlave(e.target.value)}
              placeholder="Ej.: @minegocio o el número de celular"
              className="h-12 rounded-md border border-line bg-ground px-3 text-body"
            />
          </label>
          <label htmlFor={`${id}-titular`} className="flex flex-col gap-2 text-label">
            Titular
            <input
              id={`${id}-titular`}
              value={titular}
              maxLength={120}
              onChange={(e) => setTitular(e.target.value)}
              placeholder="A nombre de quién está la cuenta"
              className="h-12 rounded-md border border-line bg-ground px-3 text-body"
            />
          </label>
          <button type="submit" disabled={ocupado} className="h-12 self-start rounded-lg bg-ink px-5 text-label text-on-ink disabled:opacity-70">
            Guardar llave
          </button>
        </form>

        <section aria-labelledby={`${id}-qr`} className="flex flex-col gap-4">
          <h2 id={`${id}-qr`} className="text-heading">
            Código QR
          </h2>
          <p className="text-small text-ink-muted">El que te dio tu banco: PNG, JPEG o WebP de hasta 1 MB.</p>
          {pagos.tieneQr && (
            // eslint-disable-next-line @next/next/no-img-element
            <img
              src={`${RUTA_QR_NEGOCIO}?v=${encodeURIComponent(pagos.qrActualizadoEn ?? "")}`}
              alt="Tu código QR de Bre-B"
              className="w-full max-w-60 rounded-md"
            />
          )}
          <div className="flex flex-wrap gap-3">
            <label className="flex h-12 cursor-pointer items-center rounded-lg bg-surface px-5 text-label">
              {pagos.tieneQr ? "Cambiar el QR" : "Subir el QR"}
              <input
                type="file"
                accept="image/png,image/jpeg,image/webp"
                disabled={ocupado}
                onChange={(e) => {
                  alElegirArchivo(e.target.files?.[0]);
                  e.target.value = "";
                }}
                className="sr-only"
              />
            </label>
            {pagos.tieneQr && (
              <button type="button" disabled={ocupado} onClick={() => void hacer(borrarQr, "Quitamos el QR.")} className="h-12 rounded-lg px-4 text-label text-ink-muted">
                Quitar el QR
              </button>
            )}
          </div>
        </section>

        <div aria-live="polite">
          {mensaje && (
            <p className={`flex items-start gap-2 text-small ${mensaje.error ? "text-danger" : "text-ink"}`} role={mensaje.error ? "alert" : "status"}>
              {mensaje.error ? (
                <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="shrink-0" />
              ) : (
                <CircleCheck size={18} strokeWidth={2} aria-hidden="true" className="shrink-0" />
              )}
              {mensaje.texto}
            </p>
          )}
        </div>
      </main>
    </div>
  );
}
