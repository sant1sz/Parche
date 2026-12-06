"use client";

import { Bell, BellOff, CircleAlert } from "lucide-react";
import { useCallback, useEffect, useRef, useState } from "react";
import { ErrorApi } from "@/lib/api";
import { dispositivo } from "@/lib/instalacion";
import { comoDesbloquear, estadoNotificaciones, QUE_LE_LLEGA, type EstadoNotificaciones } from "@/lib/notificaciones";
import {
  activar,
  desactivar,
  obtenerClavePush,
  probarNotificacion,
  pushSoportado,
  registroDeLaApp,
  renovar,
  suscripcionVigente,
} from "@/lib/push";
import type { Rol } from "@/lib/sesion";

type Listo = {
  estado: EstadoNotificaciones;
  ios: boolean;
  clave: string | null;
  registro: ServiceWorkerRegistration | null;
  suscripcion: PushSubscription | null;
};

/**
 * "Notificaciones" (docs/diseno, "Notificaciones"): cada persona del personal las activa en su
 * dispositivo. El permiso se pide solo al tocar "Activar notificaciones". Si el servidor no las tiene
 * configuradas o el navegador no las soporta, no aparece. Al abrir, una suscripción vigente se renueva
 * en el servidor (vencen a los 30 días sin abrir la app).
 */
export function TarjetaNotificaciones({ rol }: { rol: Rol }) {
  const [listo, setListo] = useState<Listo | null>(null);
  const [ocupado, setOcupado] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [probada, setProbada] = useState(false);
  const titulo = useRef<HTMLHeadingElement>(null);

  const leer = useCallback(async (): Promise<Listo> => {
    const { instalada, ios } = dispositivo();
    const soportado = pushSoportado();
    const clave = await obtenerClavePush()
      .then((r) => r.clavePublica)
      .catch(() => null);
    const registro = clave && soportado ? await registroDeLaApp() : null;
    const suscripcion = registro && clave ? await suscripcionVigente(registro, clave) : null;
    const permiso = soportado ? Notification.permission : "default";
    const estado = estadoNotificaciones({ clave, soportado: soportado && registro !== null, ios, instalada, permiso, suscrita: suscripcion !== null });
    return { estado, ios, clave, registro, suscripcion };
  }, []);

  useEffect(() => {
    let vigente = true;
    void leer().then((leido) => {
      if (!vigente) return;
      setListo(leido);
      // Le recuerda al servidor que este dispositivo sigue. Si falla, se intenta la próxima vez.
      if (leido.estado === "activas" && leido.suscripcion) void renovar(leido.suscripcion).catch(() => undefined);
    });
    return () => {
      vigente = false;
    };
  }, [leer]);

  if (!listo || listo.estado === "oculta") return null;

  const alActivar = async () => {
    if (!listo.registro || !listo.clave) return;
    setOcupado(true);
    setError(null);
    try {
      // Directo desde el toque: el iPhone solo pide el permiso así.
      await activar(listo.registro, listo.clave);
      setListo(await leer());
      titulo.current?.focus();
    } catch (e) {
      setError(e instanceof ErrorApi ? e.message : "No pudimos activarlas. Intenta de nuevo.");
    } finally {
      setOcupado(false);
    }
  };

  const alProbar = async () => {
    if (!listo.suscripcion) return;
    setOcupado(true);
    setError(null);
    setProbada(false);
    try {
      await probarNotificacion(listo.suscripcion.endpoint);
      setProbada(true);
    } catch (e) {
      setError(e instanceof ErrorApi ? e.message : "No pudimos enviar la de prueba. Intenta de nuevo.");
    } finally {
      setOcupado(false);
    }
  };

  const alDesactivar = async () => {
    if (!listo.suscripcion) return;
    setOcupado(true);
    setError(null);
    setProbada(false);
    await desactivar(listo.suscripcion);
    setListo(await leer());
    setOcupado(false);
    titulo.current?.focus();
  };

  return (
    <section aria-labelledby="notificaciones-titulo" className="mt-3 flex flex-col gap-3 rounded-lg border border-line p-4">
      <h2 id="notificaciones-titulo" ref={titulo} tabIndex={-1} className="text-heading outline-none">
        Notificaciones
      </h2>
      <p className="text-body text-ink-muted">{QUE_LE_LLEGA[rol]}</p>

      {listo.estado === "instalar-primero" && (
        <p className="text-body text-ink">En el iPhone llegan con Parche instalada. Agrégala a inicio y actívalas desde ahí.</p>
      )}

      {listo.estado === "bloqueadas" && (
        <div className="flex items-start gap-3">
          <BellOff size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
          <p className="text-body text-ink">
            Las notificaciones están bloqueadas para Parche. <span className="text-ink-muted">{comoDesbloquear(listo.ios)}</span>
          </p>
        </div>
      )}

      {listo.estado === "activar" && (
        <button
          type="button"
          onClick={() => void alActivar()}
          disabled={ocupado}
          className="flex h-12 items-center justify-center gap-2 self-start rounded-md bg-surface px-4 text-label text-ink"
        >
          <Bell size={20} strokeWidth={2} aria-hidden="true" />
          {ocupado ? "Activando…" : "Activar notificaciones"}
        </button>
      )}

      {listo.estado === "activas" && (
        <>
          <p className="flex items-center gap-2 text-body text-ink">
            <Bell size={20} strokeWidth={2} aria-hidden="true" className="shrink-0" />
            Activas en este celular.
          </p>
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => void alProbar()}
              disabled={ocupado}
              className="flex h-12 items-center justify-center rounded-md bg-surface px-4 text-label text-ink"
            >
              Probar
            </button>
            <button
              type="button"
              onClick={() => void alDesactivar()}
              disabled={ocupado}
              className="flex h-12 items-center px-3 text-label text-ink-muted"
            >
              Desactivar
            </button>
          </div>
        </>
      )}

      <p role="status" className="text-small text-ink-muted empty:hidden">
        {probada ? "Enviamos una de prueba. Debe llegar en unos segundos." : ""}
      </p>
      {error && (
        <p role="alert" className="flex items-start gap-2 text-small text-danger">
          <CircleAlert size={16} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
          {error}
        </p>
      )}
    </section>
  );
}
