"use client";

import { ArrowLeft, Ban, BellOff, CircleAlert } from "lucide-react";
import Link from "next/link";
import { useCallback, useEffect, useRef, useState } from "react";
import { Logotipo } from "@/components/Logotipo";
import { NotaItem } from "@/components/NotaItem";
import { ErrorApi } from "@/lib/api";
import { accionDeCocina, pedidosDeLaCocina, type AccionCocina, type Cocina, type LineaPedido, type PedidoCocina } from "@/lib/cocina";
import { DESHACER_MS, accionSigueValida, espera, idsNuevos, llegaronNuevos, segundosParaEnviar, textoDelEstado, tituloDeLaPestana } from "@/lib/cocina-logica";
import { type EstadoEnVivo } from "@/lib/en-vivo";
import { RUTA_INGRESO, RUTA_INICIO, usuarioActual, type UsuarioSesion } from "@/lib/sesion";
import { activarTimbre, sonarTimbre } from "@/lib/timbre";
import { useEnVivo } from "@/lib/use-en-vivo";

const CADA = 15_000;
const CADA_EN_VIVO = 60_000;

const TEXTO_EN_VIVO: Record<EstadoEnVivo, string> = {
  "en-vivo": "En vivo",
  reconectando: "Reconectando: se actualiza cada 15 segundos",
  conectando: "Conectando",
  pausado: "En pausa",
  terminado: "Sin conexión",
};

type Estado =
  | { tipo: "cargando" }
  | { tipo: "sinPermiso" }
  | { tipo: "error"; mensaje: string }
  | { tipo: "listo"; usuario: UsuarioSesion; cocina: Cocina; sinActualizar: boolean };

/** Un "Listo" o un "Entregado" que espera DESHACER_MS antes de enviarse. */
type Pendiente = { accion: "listo" | "entregado"; vence: number };

/**
 * La pantalla de la cocina (rol cocina o dueño): lo que hay que preparar, por mesa, y lo que está
 * listo para llevar. Docs: docs/diseno, "Pantalla de cocina".
 */
export function PantallaCocina() {
  const [estado, setEstado] = useState<Estado>({ tipo: "cargando" });
  const [enTurno, setEnTurno] = useState(false);
  const [sonido, setSonido] = useState(false);
  const [pendientes, setPendientes] = useState<ReadonlyMap<number, Pendiente>>(new Map());
  const [enviando, setEnviando] = useState<ReadonlySet<number>>(new Set());
  const [aviso, setAviso] = useState<string | null>(null);
  // La hora de la pantalla ("hace X min", "Deshacer"). Empieza en 0 porque el prerender no puede leer
  // el reloj; toma la hora real con los primeros datos, antes de mostrar ningún pedido.
  const [ahora, setAhora] = useState(0);
  // Pedidos nuevos de la carga anterior: por los que no estaban, suena el aviso.
  const conocidos = useRef<Set<number> | null>(null);
  const enTurnoRef = useRef(false);
  const version = useRef(0);
  const terminada = useRef(false);
  const temporizadores = useRef(new Map<number, number>());
  // Copia de los pendientes para mostrar(), que no se vuelve a crear en cada render.
  const pendientesRef = useRef<ReadonlyMap<number, Pendiente>>(new Map());
  useEffect(() => {
    pendientesRef.current = pendientes;
  }, [pendientes]);

  const mostrar = useCallback((usuario: UsuarioSesion | null, cocina: Cocina) => {
    if (enTurnoRef.current && llegaronNuevos(conocidos.current, cocina).length > 0) sonarTimbre();
    conocidos.current = new Set(idsNuevos(cocina));
    // Un "Listo" o "Entregado" en cuenta regresiva que ya no aplica (lo canceló el mesero, otra pantalla
    // lo movió) se descarta: la tarjeta muestra lo que de verdad pasó y no se envía un 409 seguro.
    const vencidos = [...pendientesRef.current].filter(([id, p]) => !accionSigueValida(cocina, id, p.accion)).map(([id]) => id);
    if (vencidos.length > 0) {
      vencidos.forEach((id) => {
        window.clearTimeout(temporizadores.current.get(id));
        temporizadores.current.delete(id);
      });
      setPendientes((p) => {
        const otro = new Map(p);
        vencidos.forEach((id) => otro.delete(id));
        return otro;
      });
    }
    setAhora(Date.now());
    setEstado((anterior) => {
      const quien = usuario ?? (anterior.tipo === "listo" ? anterior.usuario : null);
      return quien ? { tipo: "listo", usuario: quien, cocina, sinActualizar: false } : anterior;
    });
  }, []);

  /** Trae la pantalla. Un 401 lleva al ingreso; un 403 (un mesero), al aviso de permiso. */
  const cargar = useCallback(async () => {
    const inicio = version.current;
    try {
      const [usuario, cocina] = await Promise.all([usuarioActual(), pedidosDeLaCocina()]);
      if (version.current === inicio) mostrar(usuario, cocina);
    } catch (e) {
      if (e instanceof ErrorApi && e.status === 401) {
        terminada.current = true;
        window.location.replace(`${RUTA_INGRESO}?siguiente=/personal/cocina`);
      } else if (e instanceof ErrorApi && e.status === 403) {
        terminada.current = true;
        setEstado({ tipo: "sinPermiso" });
      } else {
        setEstado((anterior) =>
          anterior.tipo === "listo"
            ? { ...anterior, sinActualizar: true }
            : { tipo: "error", mensaje: e instanceof ErrorApi ? e.message : "No pudimos cargar la cocina." },
        );
      }
    }
  }, [mostrar]);

  // Tiempo real: cada aviso de la cocina recarga la pantalla (lib/en-vivo.ts).
  const enVivo = useEnVivo("/api/cocina/eventos", {
    eventos: ["pedidos"],
    alCambio: () => void cargar(),
    alConectar: () => void cargar(),
    comprobar: async () => {
      await cargar();
      return terminada.current ? "terminar" : "seguir";
    },
  });

  useEffect(() => {
    void cargar();
  }, [cargar]);

  // Respaldo: cada 15 s sin conexión en vivo; con ella, cada minuto.
  useEffect(() => {
    const intervalo = window.setInterval(() => {
      if (document.visibilityState === "visible" && !terminada.current) void cargar();
    }, enVivo === "en-vivo" ? CADA_EN_VIVO : CADA);
    return () => window.clearInterval(intervalo);
  }, [enVivo, cargar]);

  // Reloj de la pantalla: "hace X min" y la cuenta regresiva de "Deshacer".
  useEffect(() => {
    const intervalo = window.setInterval(() => setAhora(Date.now()), 1000);
    return () => window.clearInterval(intervalo);
  }, []);

  const cocina = estado.tipo === "listo" ? estado.cocina : null;
  useEffect(() => {
    document.title = tituloDeLaPestana(cocina);
  }, [cocina]);

  useEffect(() => {
    if (!aviso) return;
    const t = window.setTimeout(() => setAviso(null), 6000);
    return () => window.clearTimeout(t);
  }, [aviso]);

  // La pantalla no se apaga mientras dura el turno (si el navegador lo permite). Se pierde al ocultar
  // la pestaña, así que se vuelve a pedir al volver.
  useEffect(() => {
    if (!enTurno || !("wakeLock" in navigator)) return;
    let bloqueo: WakeLockSentinel | null = null;
    const pedir = () => {
      if (document.visibilityState !== "visible") return;
      navigator.wakeLock.request("screen").then((b) => (bloqueo = b), () => undefined);
    };
    pedir();
    document.addEventListener("visibilitychange", pedir);
    return () => {
      document.removeEventListener("visibilitychange", pedir);
      void bloqueo?.release();
    };
  }, [enTurno]);

  // Al salir de la pantalla, los cambios con "Deshacer" que no se enviaron se descartan.
  useEffect(() => {
    const pendientesAlSalir = temporizadores.current;
    return () => pendientesAlSalir.forEach((t) => window.clearTimeout(t));
  }, []);

  // El turno empieza enseguida; el sonido se activa aparte. Si el navegador no lo desbloquea, arriba
  // queda "Sonido apagado: toca para activarlo", pero la cocina nunca se queda en esta pantalla.
  function empezarTurno() {
    enTurnoRef.current = true;
    setEnTurno(true);
    void activarTimbre().then(setSonido);
  }

  async function activarSonido() {
    setSonido(await activarTimbre());
  }

  async function hacer(idPedido: number, accion: AccionCocina) {
    setEnviando((s) => new Set(s).add(idPedido));
    // Cada acción tiene su número: si mientras tanto empezó otra (o una recarga), esta respuesta puede
    // ser más vieja que lo que ya se ve. No se aplica, y se pide el estado de ahora.
    const mia = ++version.current;
    try {
      const cocina = await accionDeCocina(idPedido, accion);
      if (version.current === mia) mostrar(null, cocina);
      else void cargar();
    } catch (e) {
      if (e instanceof ErrorApi && e.status === 401) {
        window.location.replace(`${RUTA_INGRESO}?siguiente=/personal/cocina`);
        return;
      }
      setAviso(e instanceof ErrorApi ? e.message : "No pudimos hacerlo. Intenta de nuevo.");
      void cargar();
    } finally {
      setEnviando((s) => {
        const otro = new Set(s);
        otro.delete(idPedido);
        return otro;
      });
    }
  }

  /** "Listo", "Ya está listo" y "Entregado": se envían después de DESHACER_MS, salvo que se deshagan. */
  function conDeshacer(idPedido: number, accion: "listo" | "entregado") {
    const vence = Date.now() + DESHACER_MS;
    setPendientes((p) => new Map(p).set(idPedido, { accion, vence }));
    setAhora(Date.now());
    const t = window.setTimeout(() => {
      temporizadores.current.delete(idPedido);
      setPendientes((p) => {
        const otro = new Map(p);
        otro.delete(idPedido);
        return otro;
      });
      void hacer(idPedido, accion);
    }, DESHACER_MS);
    temporizadores.current.set(idPedido, t);
  }

  function deshacer(idPedido: number) {
    window.clearTimeout(temporizadores.current.get(idPedido));
    temporizadores.current.delete(idPedido);
    setPendientes((p) => {
      const otro = new Map(p);
      otro.delete(idPedido);
      return otro;
    });
  }

  if (estado.tipo === "cargando") {
    return (
      <main className="flex flex-1 items-center justify-center px-6 py-6">
        <p className="text-cocina-etiqueta text-ink-muted" role="status">
          Cargando la cocina…
        </p>
      </main>
    );
  }
  if (estado.tipo === "sinPermiso" || estado.tipo === "error") {
    return (
      <main className="flex flex-1 flex-col items-start justify-center gap-4 px-6 py-6">
        <p role="alert" className="flex items-start gap-3 text-body text-danger">
          <CircleAlert size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
          {estado.tipo === "sinPermiso" ? "Esta pantalla es para la cocina y los dueños." : estado.mensaje}
        </p>
        <Link href={RUTA_INICIO} className="flex h-12 items-center rounded-md bg-surface px-4 text-label">
          Volver al inicio
        </Link>
      </main>
    );
  }

  const { usuario } = estado;
  const listos = estado.cocina.listos;
  const mesas = estado.cocina.mesas;
  const acciones = { pendientes, enviando, ahora, hacer, conDeshacer, deshacer };

  return (
    <div data-theme={usuario.negocio.tema} className="flex flex-1 flex-col bg-ground text-ink">
      <header className="flex flex-wrap items-center justify-between gap-x-6 gap-y-3 border-b border-line px-6 py-4">
        <div className="flex items-center gap-4">
          <Link
            href={RUTA_INICIO}
            aria-label="Volver al inicio"
            className="flex size-12 items-center justify-center rounded-md bg-surface"
          >
            <ArrowLeft size={22} strokeWidth={2} aria-hidden="true" />
          </Link>
          <Logotipo />
          <h1 className="text-title">Cocina</h1>
        </div>
        <div className="flex flex-wrap items-center gap-x-6 gap-y-2 text-cocina-etiqueta">
          <span role="status" className="text-ink-muted">
            {TEXTO_EN_VIVO[enVivo]}
          </span>
          {enTurno && !sonido && (
            <button
              type="button"
              onClick={() => void activarSonido()}
              className="flex h-12 items-center gap-2 rounded-md bg-surface px-4"
            >
              <BellOff size={22} strokeWidth={2} aria-hidden="true" />
              Sonido apagado: toca para activarlo
            </button>
          )}
          <span className="text-ink-muted">
            {usuario.negocio.nombre}
            {usuario.negocio.demo ? ", demo" : ""}
          </span>
        </div>
      </header>

      {(aviso || estado.sinActualizar) && (
        <p role="alert" className="flex items-center gap-3 px-6 pt-4 text-cocina-etiqueta text-danger">
          <CircleAlert size={22} strokeWidth={2} aria-hidden="true" className="shrink-0" />
          {aviso ?? "No pudimos actualizar la pantalla. Lo intentamos de nuevo en unos segundos."}
        </p>
      )}

      <main className="flex flex-1 flex-col gap-6 p-6 lg:flex-row">
        <section aria-label="Por preparar" className="flex-1">
          {mesas.length === 0 ? (
            <p className="text-cocina-nota text-ink-muted">No hay pedidos por preparar.</p>
          ) : (
            // Columnas de al menos 27rem (432 px) que crecen para llenar el ancho (auto-fit: sin
            // columnas vacías). Así entran dos columnas a 1366 px (aun con la barra de desplazamiento de
            // Windows, 15 px) y tres a 1920: ver todas las mesas sin tocar la pantalla importa más que un
            // nombre largo en dos líneas (con sangría colgante).
            <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,27rem),1fr))] items-start gap-6">
              {mesas.map((mesa) => (
                <article key={mesa.idSesion} aria-label={`Mesa ${mesa.numero}`} className="flex flex-col rounded-lg bg-surface">
                  <h2 className="px-5 pt-4 text-cocina-mesa">Mesa {mesa.numero}</h2>
                  <ul className="flex flex-col gap-4 p-5 pt-4">
                    {mesa.pedidos.map((pedido) => (
                      <BloquePedido key={pedido.id} pedido={pedido} {...acciones} />
                    ))}
                  </ul>
                </article>
              ))}
            </div>
          )}
        </section>

        <aside aria-labelledby="listos" className="flex w-full flex-col gap-4 lg:sticky lg:top-6 lg:w-72 lg:shrink-0 lg:self-start xl:w-96">
          <h2 id="listos" className="text-title">
            Listos para llevar
          </h2>
          {listos.length === 0 ? (
            <p className="text-cocina-nota text-ink-muted">Nada listo por ahora.</p>
          ) : (
            <ul className="flex flex-col gap-4">
              {listos.map((pedido) => (
                <li key={pedido.id} className="flex flex-col overflow-hidden rounded-lg bg-surface">
                  <Franja pedido={pedido} desde={pedido.listoEn ?? pedido.visibleDesde} ahora={ahora} />
                  <div className="flex flex-col gap-3 p-4">
                    <p className="text-cocina-linea">Mesa {pedido.numeroMesa}</p>
                    <Lineas lineas={pedido.lineas} pequenas />
                    <AccionesListo pedido={pedido} {...acciones} />
                  </div>
                </li>
              ))}
            </ul>
          )}
        </aside>
      </main>

      {!enTurno && (
        <div
          role="dialog"
          aria-modal="true"
          aria-labelledby="empezar-turno"
          className="fixed inset-0 z-30 flex flex-col items-center justify-center gap-6 bg-ground px-6 text-center"
        >
          <Logotipo tamano="display" />
          <h1 id="empezar-turno" className="text-display">
            Cocina de {usuario.negocio.nombre}
          </h1>
          <p className="max-w-xl text-cocina-nota text-ink-muted">
            Toca para empezar. Así suena el aviso de cada pedido nuevo y la pantalla no se apaga.
          </p>
          <button
            type="button"
            autoFocus
            onClick={empezarTurno}
            className="h-20 rounded-lg bg-ink px-10 text-cocina-linea text-on-ink"
          >
            Empezar turno
          </button>
        </div>
      )}
    </div>
  );
}

// -----------------------------------------------------------------------------------------------

type Acciones = {
  pendientes: ReadonlyMap<number, Pendiente>;
  enviando: ReadonlySet<number>;
  ahora: number;
  hacer: (id: number, accion: AccionCocina) => Promise<void>;
  conDeshacer: (id: number, accion: "listo" | "entregado") => void;
  deshacer: (id: number) => void;
};

const PRINCIPAL = "flex h-16 items-center justify-center rounded-lg bg-ink px-5 text-cocina-etiqueta text-on-ink disabled:opacity-70";
const SECUNDARIO = "flex h-16 items-center justify-center rounded-lg bg-surface px-5 text-cocina-etiqueta text-ink disabled:opacity-70";
/** Mientras corre la cuenta regresiva, "Deshacer" es lo único que se puede hacer con el pedido. */
const DESHACER = "flex h-16 items-center justify-center rounded-lg bg-ink px-6 text-cocina-etiqueta text-on-ink";

/** Franja de estado: el estado escrito a la izquierda y cuánto lleva, a la derecha. */
function Franja({ pedido, desde, ahora }: { pedido: PedidoCocina; desde: string; ahora: number }) {
  const color = pedido.cancelado
    ? "bg-surface text-ink"
    : pedido.estado === "RECIBIDO"
      ? "franja-nuevo"
      : pedido.estado === "LISTO"
        ? "bg-estado-listo text-on-accent"
        : "bg-surface text-ink";
  return (
    <div className={`flex items-center justify-between gap-3 px-4 py-2 text-cocina-etiqueta ${color}`}>
      <span className="flex items-center gap-2">
        {pedido.cancelado && <Ban size={22} strokeWidth={2.5} aria-hidden="true" />}
        {textoDelEstado(pedido.estado, pedido.cancelado)}
      </span>
      <span className="whitespace-nowrap">{espera(desde, ahora)}</span>
    </div>
  );
}

/**
 * "12 × Arepa de chócolo con quesito" con sangría colgante: si el nombre no cabe, su segunda línea (y la
 * nota) empieza donde empieza el nombre, no debajo de "12 ×", y se lee como un solo producto.
 */
function Lineas({ lineas, tachadas = false, pequenas = false }: { lineas: LineaPedido[]; tachadas?: boolean; pequenas?: boolean }) {
  return (
    <ul className="flex flex-col gap-2">
      {lineas.map((linea, i) => (
        <li
          key={i}
          className={`flex gap-x-2 ${pequenas ? "text-cocina-nota" : "text-cocina-linea"} ${tachadas ? "text-ink-muted line-through" : ""}`}
        >
          <span className="shrink-0">{linea.cantidad} ×</span>
          <span className="min-w-0">
            <span data-producto className="block">
              {linea.producto}
            </span>
            {!tachadas && <NotaItem nota={linea.nota} tamano="cocina" />}
          </span>
        </li>
      ))}
    </ul>
  );
}

/** Un pedido dentro de la tarjeta de su mesa. */
function BloquePedido({ pedido, ...acciones }: { pedido: PedidoCocina } & Acciones) {
  const { pendientes, enviando, ahora, hacer, conDeshacer, deshacer } = acciones;
  const pendiente = pendientes.get(pedido.id);
  const ocupado = enviando.has(pedido.id);
  return (
    <li className="flex flex-col overflow-hidden rounded-md bg-ground">
      <Franja pedido={pedido} desde={pedido.visibleDesde} ahora={ahora} />
      <div className="flex flex-col gap-4 p-4">
        {pedido.cancelado && <p className="text-cocina-nota">El mesero lo canceló.</p>}
        <Lineas lineas={pedido.lineas} tachadas={pedido.cancelado} />
        {pendiente ? (
          <Deshacer pendiente={pendiente} ahora={ahora} alDeshacer={() => deshacer(pedido.id)} />
        ) : pedido.cancelado ? (
          <button type="button" disabled={ocupado} onClick={() => void hacer(pedido.id, "cancelacion-vista")} className={PRINCIPAL}>
            Entendido
          </button>
        ) : pedido.estado === "RECIBIDO" ? (
          <div className="flex flex-wrap gap-3">
            <button type="button" disabled={ocupado} onClick={() => void hacer(pedido.id, "empezar")} className={`${PRINCIPAL} flex-1 basis-36`}>
              Empezar
            </button>
            <button type="button" disabled={ocupado} onClick={() => conDeshacer(pedido.id, "listo")} className={`${SECUNDARIO} flex-1 basis-36`}>
              Ya está listo
            </button>
          </div>
        ) : (
          <button type="button" disabled={ocupado} onClick={() => conDeshacer(pedido.id, "listo")} className={PRINCIPAL}>
            Listo
          </button>
        )}
      </div>
    </li>
  );
}

function AccionesListo({ pedido, ...acciones }: { pedido: PedidoCocina } & Acciones) {
  const pendiente = acciones.pendientes.get(pedido.id);
  if (pendiente) {
    return <Deshacer pendiente={pendiente} ahora={acciones.ahora} alDeshacer={() => acciones.deshacer(pedido.id)} />;
  }
  return (
    <button
      type="button"
      disabled={acciones.enviando.has(pedido.id)}
      onClick={() => acciones.conDeshacer(pedido.id, "entregado")}
      className={PRINCIPAL}
    >
      Entregado
    </button>
  );
}

function Deshacer({ pendiente, ahora, alDeshacer }: { pendiente: Pendiente; ahora: number; alDeshacer: () => void }) {
  const segundos = segundosParaEnviar(pendiente.vence, ahora);
  return (
    <div className="flex items-center gap-3">
      <p role="status" className="flex-1 text-cocina-etiqueta">
        {pendiente.accion === "listo" ? "Listo" : "Entregado"} en {Math.max(1, segundos)} s
      </p>
      <button type="button" onClick={alDeshacer} className={DESHACER}>
        Deshacer
      </button>
    </div>
  );
}
