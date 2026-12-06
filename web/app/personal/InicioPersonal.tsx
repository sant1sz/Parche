"use client";

import { LogOut } from "lucide-react";
import Link from "next/link";
import { useCallback, useEffect, useRef, useState } from "react";
import { Logotipo } from "@/components/Logotipo";
import { ErrorApi } from "@/lib/api";
import { NOMBRE_DEL_ROL, RUTA_INGRESO, salir, usuarioActual, type UsuarioSesion } from "@/lib/sesion";
import { desactivarAlSalir } from "@/lib/push";
import { TarjetaInstalar } from "./TarjetaInstalar";
import { TarjetaNotificaciones } from "./TarjetaNotificaciones";

type Estado =
  | { tipo: "cargando" }
  | { tipo: "listo"; usuario: UsuarioSesion }
  | { tipo: "error"; mensaje: string };

/**
 * Inicio provisional del personal: confirma con quién está la sesión. Las pantallas de trabajo
 * (panel del dueño) llegan en la fase 2.
 */
export function InicioPersonal() {
  const [estado, setEstado] = useState<Estado>({ tipo: "cargando" });
  const [saliendo, setSaliendo] = useState(false);
  const saludo = useRef<HTMLHeadingElement>(null);
  const enfocarSaludo = useCallback(() => saludo.current?.focus(), []);

  const cerrarSesion = useCallback(async () => {
    setSaliendo(true);
    // Primero las notificaciones de este dispositivo: después de salir, la API ya no lo permite.
    await desactivarAlSalir();
    await salir().catch(() => undefined);
    // Navegación completa: descarta todo el estado de la sesión anterior (Next conserva el estado
    // de las rutas visitadas, y el formulario de ingreso volvería tal como quedó).
    window.location.replace(RUTA_INGRESO);
  }, []);

  const cargar = useCallback(async () => {
    setEstado({ tipo: "cargando" });
    try {
      setEstado({ tipo: "listo", usuario: await usuarioActual() });
    } catch (e) {
      if (e instanceof ErrorApi && e.status === 401) {
        // Sesión vencida o inválida: se borra la cookie y se vuelve al ingreso.
        await cerrarSesion();
        return;
      }
      setEstado({ tipo: "error", mensaje: e instanceof ErrorApi ? e.message : "Algo salió mal." });
    }
  }, [cerrarSesion]);

  useEffect(() => {
    // Carga inicial de la sesión al abrir la página.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void cargar();
  }, [cargar]);

  if (estado.tipo === "cargando") {
    return (
      <main className="flex flex-1 items-center justify-center px-5 py-6">
        <p className="text-small text-ink-muted" role="status">
          Cargando…
        </p>
      </main>
    );
  }

  if (estado.tipo === "error") {
    return (
      <main className="flex flex-1 flex-col items-start justify-center gap-4 px-5 py-6">
        <p role="alert" className="text-body">
          {estado.mensaje}
        </p>
        <button type="button" onClick={() => void cargar()} className="h-12 rounded-md bg-surface px-4 text-label">
          Intentar de nuevo
        </button>
      </main>
    );
  }

  const { usuario } = estado;
  const primerNombre = usuario.nombre.split(" ")[0];

  return (
    <div data-theme={usuario.negocio.tema} className="flex flex-1 flex-col bg-ground text-ink">
      <header className="flex items-start justify-between gap-3 px-5 pt-6">
        <Logotipo />
        <div className="flex flex-col items-end gap-1 text-right text-small text-ink-muted">
          <span>{usuario.negocio.nombre}</span>
          {usuario.negocio.demo && <span>Demo</span>}
        </div>
      </header>

      <main className="flex flex-1 flex-col justify-center gap-3 px-5 py-6">
        <h1 ref={saludo} tabIndex={-1} className="text-display outline-none">
          Hola, {primerNombre}
        </h1>
        <p className="text-body text-ink-muted">
          Ingresaste como {NOMBRE_DEL_ROL[usuario.rol].toLowerCase()} en {usuario.negocio.nombre}.
          {usuario.rol === "COCINA"
            ? " Desde aquí abres la pantalla de la cocina."
            : usuario.rol === "DUENO"
              ? " Desde aquí ves las mesas abiertas y la cocina."
              : " Desde aquí puedes ver las mesas abiertas."}
        </p>
        <TarjetaInstalar alQuedarVacia={enfocarSaludo} />
        <TarjetaNotificaciones rol={usuario.rol} />
      </main>

      <footer className="flex flex-col gap-3 px-5 pb-6 md:flex-row">
        {(usuario.rol === "MESERO" || usuario.rol === "DUENO") && (
          <Link
            href="/personal/mesas"
            className="flex h-14 w-full items-center justify-center rounded-lg bg-accent px-4 text-label text-on-accent md:w-auto"
          >
            Ver las mesas
          </Link>
        )}
        {(usuario.rol === "COCINA" || usuario.rol === "DUENO") && (
          <Link
            href="/personal/cocina"
            className={`flex h-14 w-full items-center justify-center rounded-lg px-4 text-label md:w-auto ${
              usuario.rol === "COCINA" ? "bg-accent text-on-accent" : "bg-surface text-ink"
            }`}
          >
            Abrir la cocina
          </Link>
        )}
        {usuario.rol === "DUENO" && (
          <Link
            href="/personal/pagos"
            className="flex h-14 w-full items-center justify-center rounded-lg bg-surface px-4 text-label text-ink md:w-auto"
          >
            Pagos y Wi-Fi
          </Link>
        )}
        <button
          type="button"
          onClick={() => void cerrarSesion()}
          disabled={saliendo}
          className="flex h-14 w-full items-center justify-center gap-2 rounded-lg bg-surface px-4 text-label text-ink md:w-auto"
        >
          <LogOut size={20} strokeWidth={2} aria-hidden="true" />
          {saliendo ? "Saliendo…" : "Salir"}
        </button>
      </footer>
    </div>
  );
}
