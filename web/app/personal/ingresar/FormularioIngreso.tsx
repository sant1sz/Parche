"use client";

import { CircleAlert, Eye, EyeOff } from "lucide-react";
import { useRouter } from "next/navigation";
import { useEffect, useId, useState, type FormEvent } from "react";
import { ErrorApi } from "@/lib/api";
import { destinoSeguro, ingresar } from "@/lib/sesion";

type ErroresDeCampo = { correo?: string; contrasena?: string };

export function FormularioIngreso() {
  const router = useRouter();
  const id = useId();
  const [correo, setCorreo] = useState("");
  const [contrasena, setContrasena] = useState("");
  const [verContrasena, setVerContrasena] = useState(false);
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [errores, setErrores] = useState<ErroresDeCampo>({});

  useEffect(() => {
    // Next conserva el estado de esta página cuando se navega a otra. Al dejarla, queda limpia
    // para la próxima vez: sin contraseña y con el botón listo.
    return () => {
      setContrasena("");
      setEnviando(false);
    };
  }, []);

  async function enviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault();
    const deCampo: ErroresDeCampo = {};
    if (!correo.trim()) deCampo.correo = "Escribe tu correo.";
    if (!contrasena) deCampo.contrasena = "Escribe tu contraseña.";
    setErrores(deCampo);
    setError(null);
    if (deCampo.correo || deCampo.contrasena) return;

    setEnviando(true);
    try {
      await ingresar(correo.trim(), contrasena);
      const siguiente = new URLSearchParams(window.location.search).get("siguiente");
      // El botón sigue deshabilitado mientras carga la siguiente página (evita un segundo envío).
      router.replace(destinoSeguro(siguiente));
    } catch (e) {
      setEnviando(false);
      const delServidor: ErroresDeCampo = {};
      if (e instanceof ErrorApi) {
        for (const { campo, mensaje } of e.errores) {
          if (campo === "correo" || campo === "contrasena") delServidor[campo] = mensaje;
        }
      }
      if (delServidor.correo || delServidor.contrasena) {
        setErrores(delServidor);
      } else {
        // Errores sin campo conocido (o sin errores de campo): siempre hay un mensaje general.
        setError(e instanceof ErrorApi ? e.message : "Algo salió mal. Intenta de nuevo en un momento.");
      }
    }
  }

  return (
    <form onSubmit={enviar} noValidate className="flex flex-col gap-5" aria-busy={enviando}>
      <Campo id={`${id}-correo`} etiqueta="Correo" error={errores.correo}>
        <input
          id={`${id}-correo`}
          type="email"
          inputMode="email"
          autoComplete="username"
          autoCapitalize="none"
          spellCheck={false}
          value={correo}
          onChange={(e) => setCorreo(e.target.value)}
          aria-invalid={Boolean(errores.correo)}
          aria-describedby={errores.correo ? `${id}-correo-error` : undefined}
          className="h-12 w-full rounded-md border border-line bg-surface px-4 text-body text-ink"
        />
      </Campo>

      <Campo id={`${id}-contrasena`} etiqueta="Contraseña" error={errores.contrasena}>
        <div className="relative">
          <input
            id={`${id}-contrasena`}
            type={verContrasena ? "text" : "password"}
            autoComplete="current-password"
            value={contrasena}
            onChange={(e) => setContrasena(e.target.value)}
            aria-invalid={Boolean(errores.contrasena)}
            aria-describedby={errores.contrasena ? `${id}-contrasena-error` : undefined}
            className="h-12 w-full rounded-md border border-line bg-surface pr-12 pl-4 text-body text-ink"
          />
          <button
            type="button"
            onClick={() => setVerContrasena((v) => !v)}
            aria-label={verContrasena ? "Ocultar contraseña" : "Mostrar contraseña"}
            aria-pressed={verContrasena}
            className="absolute top-0.5 right-0.5 flex size-11 items-center justify-center rounded-md text-ink-muted"
          >
            {verContrasena ? (
              <EyeOff size={20} strokeWidth={2} aria-hidden="true" />
            ) : (
              <Eye size={20} strokeWidth={2} aria-hidden="true" />
            )}
          </button>
        </div>
      </Campo>

      {error && (
        // Error sobre el fondo, en danger, siempre con ícono y mensaje (docs/diseno).
        <div role="alert" className="flex items-start gap-3 text-body text-danger">
          <CircleAlert size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
          <p>{error}</p>
        </div>
      )}

      <button
        type="submit"
        disabled={enviando}
        className="h-14 w-full rounded-lg bg-accent px-4 text-label text-on-accent disabled:opacity-70"
      >
        {enviando ? "Ingresando…" : "Ingresar"}
      </button>
    </form>
  );
}

function Campo({
  id,
  etiqueta,
  error,
  children,
}: {
  id: string;
  etiqueta: string;
  error?: string;
  children: React.ReactNode;
}) {
  return (
    <div className="flex flex-col gap-2">
      <label htmlFor={id} className="text-label">
        {etiqueta}
      </label>
      {children}
      {error && (
        <p id={`${id}-error`} className="flex items-center gap-2 text-small text-danger">
          <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="shrink-0" />
          {error}
        </p>
      )}
    </div>
  );
}
