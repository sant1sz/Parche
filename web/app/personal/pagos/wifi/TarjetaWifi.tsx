"use client";

import { ArrowLeft, CircleAlert, Printer } from "lucide-react";
import Link from "next/link";
import { useEffect, useState } from "react";
import { CodigoQr } from "@/components/CodigoQr";
import { ErrorApi } from "@/lib/api";
import { RUTA_INGRESO, usuarioActual, type UsuarioSesion } from "@/lib/sesion";
import { wifiParaPersonal, type Wifi } from "@/lib/wifi";

const RUTA_PAGOS = "/personal/pagos";

type Estado =
  | { tipo: "cargando" }
  | { tipo: "error"; mensaje: string }
  | { tipo: "listo"; usuario: UsuarioSesion; wifi: Wifi };

/**
 * La tarjeta del Wi-Fi para imprimir y dejar en las mesas o en la caja. Siempre en el tema "dia", sobre
 * papel, en medidas reales: 10 cm de ancho y el QR de 6 cm. Al imprimir solo sale la tarjeta, con su
 * borde para recortarla. Docs: docs/diseno, "Wi-Fi".
 */
export function TarjetaWifi() {
  const [estado, setEstado] = useState<Estado>({ tipo: "cargando" });

  useEffect(() => {
    let vigente = true;
    (async () => {
      try {
        const usuario = await usuarioActual();
        if (usuario.rol !== "DUENO") {
          if (vigente) setEstado({ tipo: "error", mensaje: "Esta pantalla es para el dueño del negocio." });
          return;
        }
        const wifi = await wifiParaPersonal();
        if (vigente) setEstado({ tipo: "listo", usuario, wifi });
      } catch (e) {
        if (e instanceof ErrorApi && e.status === 401) {
          window.location.replace(`${RUTA_INGRESO}?siguiente=/personal/pagos/wifi`);
          return;
        }
        if (vigente) setEstado({ tipo: "error", mensaje: e instanceof ErrorApi ? e.message : "No pudimos traer el Wi-Fi." });
      }
    })();
    return () => {
      vigente = false;
    };
  }, []);

  return (
    <div data-theme="dia" className="flex flex-1 flex-col bg-ground text-ink">
      <div className="flex flex-wrap items-center gap-3 px-5 pt-6 print:hidden">
        <Link href={RUTA_PAGOS} className="flex h-12 items-center gap-2 rounded-lg bg-surface px-4 text-label">
          <ArrowLeft size={20} strokeWidth={2} aria-hidden="true" />
          Volver
        </Link>
        {estado.tipo === "listo" && (
          <button
            type="button"
            onClick={() => window.print()}
            className="flex h-12 items-center gap-2 rounded-lg bg-accent px-5 text-label text-on-accent"
          >
            <Printer size={20} strokeWidth={2} aria-hidden="true" />
            Imprimir
          </button>
        )}
      </div>

      <main className="flex flex-1 justify-center px-5 py-8 print:p-0">
        {estado.tipo === "cargando" ? (
          <p role="status" className="text-small text-ink-muted">
            Cargando…
          </p>
        ) : estado.tipo === "error" ? (
          <div className="flex flex-col items-start gap-4">
            <p role="alert" className="flex items-start gap-3 text-body text-danger">
              <CircleAlert size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
              {estado.mensaje}
            </p>
            <Link href={RUTA_PAGOS} className="flex h-12 items-center rounded-lg bg-surface px-4 text-label">
              Ir a Pagos y Wi-Fi
            </Link>
          </div>
        ) : (
          <Tarjeta negocio={estado.usuario.negocio} wifi={estado.wifi} />
        )}
      </main>
    </div>
  );
}

function Tarjeta({ negocio, wifi }: { negocio: UsuarioSesion["negocio"]; wifi: Wifi }) {
  return (
    <article
      aria-label={`Tarjeta del Wi-Fi de ${negocio.nombre}`}
      className="flex w-[10cm] max-w-full flex-col gap-6 self-start rounded-lg border border-line p-[8mm] break-inside-avoid"
    >
      <header className="flex flex-col gap-1">
        <div className="flex items-baseline justify-between gap-3">
          <p className="font-display text-title text-ink-muted">Wi-Fi</p>
          {negocio.demo && <span className="text-small text-ink-muted">Demo</span>}
        </div>
        <h1 className="font-display text-display break-words">{negocio.nombre}</h1>
      </header>

      <CodigoQr modulos={wifi.qr} etiqueta={`Código QR del Wi-Fi ${wifi.red}`} className="size-[6cm] rounded-md" />

      <dl className="flex flex-col gap-4">
        <div className="flex flex-col gap-1">
          <dt className="text-small text-ink-muted">Red</dt>
          <dd className="text-title break-words">{wifi.red}</dd>
        </div>
        <div className="flex flex-col gap-1">
          <dt className="text-small text-ink-muted">Clave</dt>
          <dd className={wifi.clave === null ? "text-heading" : "text-title break-all"}>{wifi.clave ?? "Sin clave"}</dd>
        </div>
      </dl>

      <p className="border-t border-line pt-4 text-body">
        Escanea con la cámara para conectarte. Después, escanea el código de tu mesa para pedir.
      </p>
    </article>
  );
}
