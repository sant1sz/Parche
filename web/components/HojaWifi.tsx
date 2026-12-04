"use client";

import { CircleAlert } from "lucide-react";
import { useEffect, useState } from "react";
import { CodigoQr } from "@/components/CodigoQr";
import { Hoja } from "@/components/Hoja";
import { ErrorApi } from "@/lib/api";
import type { Wifi } from "@/lib/wifi";

/**
 * "Compartir el Wi-Fi": el QR para que otra persona se conecte con la cámara, y la red y la clave por si
 * prefiere escribirlas. La trae al abrirse (la clave no se guarda en ninguna parte del navegador).
 * Docs: docs/diseno, "Wi-Fi".
 */
export function HojaWifi({ traer, alCerrar }: { traer: () => Promise<Wifi>; alCerrar: () => void }) {
  const [wifi, setWifi] = useState<Wifi | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let vigente = true;
    traer()
      .then((w) => vigente && setWifi(w))
      .catch((e: unknown) => vigente && setError(e instanceof ErrorApi ? e.message : "No pudimos traer el Wi-Fi. Intenta de nuevo."));
    return () => {
      vigente = false;
    };
  }, [traer]);

  return (
    <Hoja titulo="Compartir el Wi-Fi" alCerrar={alCerrar}>
      {error ? (
        <p role="alert" className="flex items-start gap-2 text-body text-danger">
          <CircleAlert size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
          {error}
        </p>
      ) : !wifi ? (
        <p role="status" className="text-small text-ink-muted">
          Cargando…
        </p>
      ) : (
        <div className="flex flex-col items-center gap-5 pb-2">
          <CodigoQr modulos={wifi.qr} etiqueta={`Código QR del Wi-Fi ${wifi.red}`} className="size-60 rounded-md" />
          <p className="text-body">Que la otra persona lo escanee con la cámara: se conecta sin escribir la clave.</p>
          <dl className="grid w-full gap-3">
            <div className="flex flex-col gap-1">
              <dt className="text-small text-ink-muted">Red</dt>
              <dd className="text-heading break-words">{wifi.red}</dd>
            </div>
            <div className="flex flex-col gap-1">
              <dt className="text-small text-ink-muted">Clave</dt>
              {wifi.clave === null ? (
                <dd className="text-body">Red abierta, sin clave.</dd>
              ) : (
                <dd className="text-heading break-all">{wifi.clave}</dd>
              )}
            </div>
          </dl>
        </div>
      )}
    </Hoja>
  );
}
