"use client";

import { ArrowLeft, BellRing, CircleAlert, Clock, Plus, TriangleAlert, UserPlus, Wifi } from "lucide-react";
import Link from "next/link";
import { useCallback, useEffect, useRef, useState } from "react";
import { Avatar, colorFijo } from "@/components/Avatar";
import { Logotipo } from "@/components/Logotipo";
import { ErrorApi } from "@/lib/api";
import { hace } from "@/lib/formato";
import {
  cancelarPedido,
  cerrarMesa,
  confirmarComensales,
  entregarPedido,
  mesasAbiertas,
  retirarComensal,
  type EstadoSesion,
  type ComensalMesa,
  type CuentaMesa,
  type MesaPersonal,
  type PendientesDeAntes,
  type PendientesDeCierre,
} from "@/lib/mesa";
import { HojaWifi } from "@/components/HojaWifi";
import { abrirMesa } from "@/lib/mesero";
import { saldosPendientes, type SaldoPendiente } from "@/lib/saldos";
import { mismosPendientes } from "@/lib/saldos-logica";
import { wifiParaPersonal } from "@/lib/wifi";
import { CuentaDeMesa } from "./CuentaDeMesa";
import { HojaPendientesDeAntes, ListaDePendientes, dejaSaldo } from "./Pendientes";
import { SaldosPendientes } from "./Saldos";
import { HojaAbrirMesa, HojaAgregarPersona, estadoDePersona, rutaPedir } from "./Atender";
import { AvisoDeSonido, ListaDeLlamados } from "./Llamados";
import { avisosDe, avisosNuevos, llamadosOrdenados, tituloDeMesas } from "@/lib/llamado-logica";
import { activarTimbre, sonarLlamado, timbreActivo } from "@/lib/timbre";
import { pendientesConocidos } from "@/lib/cuenta-logica";
import { type EstadoEnVivo } from "@/lib/en-vivo";
import { NotaItem } from "@/components/NotaItem";
import { textoDelEstado } from "@/lib/cocina-logica";
import { avisoAlQuitar } from "@/lib/retirar";
import { useEnVivo } from "@/lib/use-en-vivo";
import { RUTA_INGRESO, RUTA_INICIO, usuarioActual, type UsuarioSesion } from "@/lib/sesion";

const CADA = 15_000;
const CADA_EN_VIVO = 60_000;

const TEXTO_EN_VIVO: Record<EstadoEnVivo, string> = {
  "en-vivo": "En vivo: los cambios llegan al instante.",
  reconectando: "Reconectando. Mientras tanto, se actualiza cada 15 segundos.",
  conectando: "Se actualiza sola cada 15 segundos.",
  pausado: "Se actualiza sola cada 15 segundos.",
  terminado: "Se actualiza sola cada 15 segundos.",
};

type Estado =
  | { tipo: "cargando" }
  | { tipo: "sinPermiso" }
  | { tipo: "error"; mensaje: string }
  | { tipo: "listo"; usuario: UsuarioSesion; mesas: MesaPersonal[]; saldos: SaldoPendiente[]; sinActualizar: boolean };

/** De dónde salió la hoja "Pendientes de antes": confirmar a alguien en una mesa o abrirla desde "Abrir mesa". */
type OrigenPendientes = { tipo: "confirmar"; idSesion: number; ids: number[]; para: string } | { tipo: "abrir"; idMesa: number };

type Hojas =
  | { tipo: "abrir" }
  | { tipo: "agregar"; idSesion: number }
  | { tipo: "wifi" }
  | { tipo: "pendientes"; numeroMesa: number; pendientes: PendientesDeAntes; origen: OrigenPendientes }
  | null;

/** "Confirmar a Ana" o "confirmar a los 3", para el botón y para "Revísala antes de …". */
const confirmarA = (nombres: string[]) => (nombres.length === 1 ? `confirmar a ${nombres[0]}` : `confirmar a los ${nombres.length}`);

/** Mesas abiertas del negocio para meseros y dueños: confirmar comensales, quitar a quien no está y cerrar. */
export function MesasAbiertas() {
  const [estado, setEstado] = useState<Estado>({ tipo: "cargando" });
  // Sube con cada acción del mesero: una consulta que empezó antes no debe pisar su resultado.
  const version = useRef(0);
  // La sesión terminó (401: se va al ingreso) o no tiene permiso (403): no hay más que actualizar.
  const terminada = useRef(false);
  // Llamados al mesero: si el audio está activo, la hora para "Esperando 3 min" y lo que ya sonó.
  const [sonido, setSonido] = useState(false);
  const [ahora, setAhora] = useState(0);
  const avisosConocidos = useRef<Map<number, string> | null>(null);
  // Modo mesero: "Abrir mesa", "Agregar persona", "Compartir el Wi-Fi" o "Pendientes de antes".
  const [hoja, setHoja] = useState<Hojas>(null);
  // Sesiones donde el mesero ya dijo "Es el mismo grupo": confirmar ahí no vuelve a preguntar.
  const revisadas = useRef(new Set<number>());
  // "Es el mismo grupo: ir a la mesa": la tarjeta a la que hay que llevar la vista cuando esté en pantalla.
  const [irA, setIrA] = useState<number | null>(null);
  // Después de "Es un grupo nuevo": qué se cerró, hasta que el mesero toque "Entendido".
  const [cerradaAntes, setCerradaAntes] = useState<{ numeroMesa: number; saldo: boolean; reescanear: boolean } | null>(null);

  /** Trae las mesas (y los saldos pendientes). Devuelve las mesas nuevas, o null si no se pudo. */
  const cargar = useCallback(async (): Promise<MesaPersonal[] | null> => {
    const inicio = version.current;
    try {
      const [usuario, mesas, saldos] = await Promise.all([usuarioActual(), mesasAbiertas(), saldosPendientes()]);
      if (version.current !== inicio) return mesas;
      setEstado({ tipo: "listo", usuario, mesas, saldos, sinActualizar: false });
      return mesas;
    } catch (e) {
      if (e instanceof ErrorApi && e.status === 401) {
        terminada.current = true;
        window.location.replace(`${RUTA_INGRESO}?siguiente=/personal/mesas`);
      } else if (e instanceof ErrorApi && e.status === 403) {
        terminada.current = true;
        setEstado({ tipo: "sinPermiso" });
      } else {
        // Si ya había una lista, se conserva y se avisa; si no, se muestra el error.
        setEstado((anterior) =>
          anterior.tipo === "listo"
            ? { ...anterior, sinActualizar: true }
            : { tipo: "error", mensaje: e instanceof ErrorApi ? e.message : "No pudimos cargar las mesas." },
        );
      }
      return null;
    }
  }, []);

  // Tiempo real: cada aviso de una mesa del negocio recarga la lista; al (re)conectar también. Si la
  // conexión falla, se consulta la lista: un 401 lleva al ingreso y no se reintenta (lib/en-vivo.ts).
  // El servidor la cierra a la mitad de la vida de la sesión y la reconexión renueva la cookie.
  const enVivo = useEnVivo("/api/personal/eventos", {
    eventos: ["mesas"],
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

  // Next guarda el estado de la vista al salir (por ejemplo, a "Pedir para…") y lo devuelve al volver: al
  // salir se cierra la hoja de "Abrir mesa" o de "Agregar persona", para no volver con ella abierta.
  useEffect(() => () => setHoja(null), []);

  // "Es el mismo grupo: ir a la mesa": después del render con la lista al día, la vista baja hasta la
  // tarjeta. Si no está (la mesa se cerró mientras tanto), se olvida.
  useEffect(() => {
    if (irA === null || estado.tipo !== "listo") return;
    const tarjeta = document.getElementById(`mesa-${irA}`);
    if (tarjeta) tarjeta.scrollIntoView({ block: "start" });
    // Se olvida después de este render: con la tarjeta ya se bajó; sin ella, la mesa ya no está.
    if (tarjeta || !estado.mesas.some((m) => m.idSesion === irA)) setIrA(null);
  }, [irA, estado]);

  // Actualización periódica: cada 15 s sin conexión en vivo; con ella, cada minuto (para "hace X
  // min" y las mesas que se abandonan solas). Con la pestaña oculta, nada.
  useEffect(() => {
    const intervalo = window.setInterval(() => {
      if (document.visibilityState === "visible" && !terminada.current) void cargar();
    }, enVivo === "en-vivo" ? CADA_EN_VIVO : CADA);
    return () => window.clearInterval(intervalo);
  }, [enVivo, cargar]);

  const mesasListas = estado.tipo === "listo" ? estado.mesas : null;
  const llamados = mesasListas ? llamadosOrdenados(mesasListas) : [];

  // Suena con cada llamado nuevo y con cada "Recordar" (no al cargar la primera vez), y el título de la
  // pestaña lleva la cuenta. Solo con la vista abierta y la pantalla encendida (docs/pendientes.md: Web Push).
  // Al salir de la vista, la pestaña vuelve a su título (sin "(2) Llamados").
  useEffect(() => {
    const titulo = document.title;
    return () => {
      document.title = titulo;
    };
  }, []);

  useEffect(() => {
    if (!mesasListas) return;
    const todos = llamadosOrdenados(mesasListas);
    if (avisosNuevos(avisosConocidos.current, todos) > 0) sonarLlamado();
    avisosConocidos.current = avisosDe(todos);
    document.title = tituloDeMesas(todos.length);
  }, [mesasListas]);

  // La hora para "Esperando 3 min", cada 15 s. Al volver a la pestaña, el sistema pudo suspender el audio.
  useEffect(() => {
    const tic = () => {
      setAhora(Date.now());
      setSonido(timbreActivo());
    };
    tic();
    const intervalo = window.setInterval(tic, 15_000);
    document.addEventListener("visibilitychange", tic);
    return () => {
      window.clearInterval(intervalo);
      document.removeEventListener("visibilitychange", tic);
    };
  }, []);

  const reemplazar = (mesa: MesaPersonal) => {
    version.current += 1;
    setEstado((e) => (e.tipo === "listo" ? { ...e, mesas: e.mesas.map((m) => (m.idSesion === mesa.idSesion ? mesa : m)) } : e));
  };
  // Una mesa recién abierta entra a la lista (al final: van de la que se abrió primero a la última).
  const reemplazarOAgregar = (mesa: MesaPersonal) => {
    version.current += 1;
    setEstado((e) =>
      e.tipo !== "listo"
        ? e
        : {
            ...e,
            mesas: e.mesas.some((m) => m.idSesion === mesa.idSesion)
              ? e.mesas.map((m) => (m.idSesion === mesa.idSesion ? mesa : m))
              : [...e.mesas, mesa],
          },
    );
  };
  const quitar = (idSesion: number) => {
    version.current += 1;
    setEstado((e) => (e.tipo === "listo" ? { ...e, mesas: e.mesas.filter((m) => m.idSesion !== idSesion) } : e));
  };
  // Un saldo cobrado (o dado por perdido) sale de la lista; si sigue con algo por cobrar, se actualiza.
  const cambiarSaldo = (idSesion: number, cuenta: CuentaMesa | null) => {
    version.current += 1;
    setEstado((e) =>
      e.tipo !== "listo"
        ? e
        : {
            ...e,
            saldos: cuenta
              ? e.saldos.map((s) => (s.idSesion === idSesion ? { ...s, cuenta } : s))
              : e.saldos.filter((s) => s.idSesion !== idSesion),
          },
    );
  };

  /**
   * "Es un grupo nuevo": cierra la sesión anterior (con lo pendiente: el saldo pasa a "Saldos pendientes").
   * Primero sin forzar: solo se cierra a la fuerza si lo pendiente es lo que el mesero vio en la hoja. Si
   * cambió mientras la hoja estaba abierta, la hoja muestra lo de ahora y no cierra nada. Si la sesión ya
   * estaba cerrada (un reintento después de que fallara lo siguiente), sigue como si la hubiera cerrado.
   */
  async function cerrarLaAnterior(numeroMesa: number, vistos: PendientesDeAntes, reescanear: boolean, actualizar: (p: PendientesDeAntes) => void) {
    try {
      await cerrarMesa(vistos.idSesion);
    } catch (e) {
      if (e instanceof ErrorApi && e.codigo === "CIERRE_CON_PENDIENTES") {
        const ahora = { ...(e.datos as PendientesDeCierre), idSesion: vistos.idSesion };
        if (!mismosPendientes(vistos, ahora)) {
          actualizar(ahora);
          throw new ErrorApi(409, "PENDIENTES_CAMBIARON", "La mesa cambió mientras la revisabas. Mira la lista otra vez.");
        }
        await cerrarMesa(vistos.idSesion, true);
      } else if (!(e instanceof ErrorApi && e.codigo === "MESA_CERRADA")) {
        throw e;
      }
    }
    quitar(vistos.idSesion);
    setCerradaAntes({ numeroMesa, saldo: dejaSaldo(vistos), reescanear });
  }

  /** La hoja "Pendientes de antes" con lo pendiente de ahora (cambió mientras estaba abierta). */
  const actualizarPendientes = (pendientes: PendientesDeAntes) =>
    setHoja((h) => (h?.tipo === "pendientes" ? { ...h, pendientes } : h));

  /** "Es el mismo grupo": confirmar ahí ya no pregunta otra vez, aunque la mesa siga marcada para revisar. */
  const esElMismoGrupo = (idSesion: number) => revisadas.current.add(idSesion);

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
          {estado.tipo === "sinPermiso" ? "Esta pantalla es para meseros y dueños." : estado.mensaje}
        </p>
        <Link href={RUTA_INICIO} className="flex h-12 items-center rounded-md bg-surface px-4 text-label">
          Volver al inicio
        </Link>
      </main>
    );
  }

  const { usuario, mesas, saldos } = estado;
  return (
    <div data-theme={usuario.negocio.tema} className="flex flex-1 flex-col bg-ground text-ink">
      <header className="flex items-start justify-between gap-3 px-5 pt-6">
        <div className="flex items-center gap-3">
          <Link href={RUTA_INICIO} aria-label="Volver al inicio" className="flex size-11 items-center justify-center rounded-md bg-surface">
            <ArrowLeft size={20} strokeWidth={2} aria-hidden="true" />
          </Link>
          <Logotipo />
        </div>
        <div className="flex flex-col items-end gap-1 text-right text-small text-ink-muted">
          <span>{usuario.negocio.nombre}</span>
          {usuario.negocio.demo && <span>Demo</span>}
        </div>
      </header>

      <main className="flex flex-1 flex-col gap-6 px-5 py-6">
        <div className="flex flex-col gap-1">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h1 className="text-title">Mesas abiertas</h1>
            <div className="flex shrink-0 gap-2">
              <button
                type="button"
                onClick={() => setHoja({ tipo: "wifi" })}
                aria-label="Compartir el Wi-Fi"
                className="flex size-11 items-center justify-center rounded-md bg-surface"
              >
                <Wifi size={20} strokeWidth={2} aria-hidden="true" />
              </button>
              <button
                type="button"
                onClick={() => setHoja({ tipo: "abrir" })}
                className="flex h-11 items-center gap-2 rounded-md bg-surface px-3 text-label"
              >
                <Plus size={20} strokeWidth={2} aria-hidden="true" />
                Abrir mesa
              </button>
            </div>
          </div>
          <p role="status" className="text-small text-ink-muted">
            {TEXTO_EN_VIVO[enVivo]}
          </p>
        </div>

        {cerradaAntes && (
          <div role="status" className="flex flex-col gap-3 rounded-md border border-line p-4">
            <p className="text-body">
              Cerramos la sesión anterior de la mesa {cerradaAntes.numeroMesa}.
              {cerradaAntes.saldo && " Su saldo quedó en Saldos pendientes."}
              {cerradaAntes.reescanear && " Quienes llegaron deben escanear el código otra vez."}
            </p>
            <button type="button" onClick={() => setCerradaAntes(null)} className="h-11 self-start rounded-md bg-surface px-3 text-label">
              Entendido
            </button>
          </div>
        )}

        {!sonido && <AvisoDeSonido alActivar={() => void activarTimbre().then(setSonido)} />}

        <ListaDeLlamados llamados={llamados} ahora={ahora} alCambiar={reemplazar} alRecargar={cargar} />

        {estado.sinActualizar && (
          <p role="status" className="flex items-start gap-3 text-body text-danger">
            <CircleAlert size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
            No pudimos actualizar la lista. Lo intentamos de nuevo en unos segundos.
          </p>
        )}

        {mesas.length === 0 ? (
          <p className="max-w-md text-body text-ink-muted">
            No hay mesas abiertas. Cuando alguien escanee el código de una mesa, aparecerá aquí. Si llega un grupo sin
            celulares, ábrela con &ldquo;Abrir mesa&rdquo;.
          </p>
        ) : (
          <ul className="grid gap-6 md:grid-cols-2 xl:grid-cols-3">
            {mesas.map((mesa) => (
              <TarjetaMesa
                key={mesa.idSesion}
                mesa={mesa}
                alCambiar={reemplazar}
                alCerrar={quitar}
                alRecargar={cargar}
                alAgregarPersona={() => setHoja({ tipo: "agregar", idSesion: mesa.idSesion })}
                revisada={revisadas.current.has(mesa.idSesion)}
                alPendientesDeAntes={(pendientes, ids, para) =>
                  setHoja({ tipo: "pendientes", numeroMesa: mesa.numeroMesa, pendientes, origen: { tipo: "confirmar", idSesion: mesa.idSesion, ids, para } })
                }
              />
            ))}
          </ul>
        )}

        <SaldosPendientes saldos={saldos} rol={usuario.rol} alCambiar={cambiarSaldo} alRecargar={() => void cargar()} />
      </main>

      {hoja?.tipo === "abrir" && (
        <HojaAbrirMesa
          alCerrar={() => setHoja(null)}
          alPendientes={(m, pendientes) =>
            setHoja({ tipo: "pendientes", numeroMesa: m.numero, pendientes, origen: { tipo: "abrir", idMesa: m.idMesa } })
          }
          alAbrir={(mesa) => {
            reemplazarOAgregar(mesa);
            // Abierta la mesa, lo siguiente es decir quién está.
            setHoja({ tipo: "agregar", idSesion: mesa.idSesion });
          }}
        />
      )}
      {hoja?.tipo === "agregar" &&
        (() => {
          const mesa = mesas.find((m) => m.idSesion === hoja.idSesion);
          return mesa ? <HojaAgregarPersona mesa={mesa} alCambiar={reemplazarOAgregar} alCerrar={() => setHoja(null)} /> : null;
        })()}
      {hoja?.tipo === "wifi" && <HojaWifi traer={wifiParaPersonal} alCerrar={() => setHoja(null)} />}
      {hoja?.tipo === "pendientes" &&
        (() => {
          const { numeroMesa, pendientes, origen } = hoja;
          return origen.tipo === "confirmar" ? (
            <HojaPendientesDeAntes
              numeroMesa={numeroMesa}
              pendientes={pendientes}
              para={origen.para}
              alCerrar={() => setHoja(null)}
              mismo={{
                texto: "Es el mismo grupo: confirmar",
                accion: async () => {
                  reemplazar(await confirmarComensales(origen.idSesion, origen.ids, true));
                  esElMismoGrupo(origen.idSesion);
                  setHoja(null);
                },
              }}
              nuevo={{
                texto: "Es un grupo nuevo: cerrar la anterior",
                accion: async () => {
                  await cerrarLaAnterior(numeroMesa, pendientes, true, actualizarPendientes);
                  setHoja(null);
                  void cargar();
                },
              }}
            />
          ) : (
            <HojaPendientesDeAntes
              numeroMesa={numeroMesa}
              pendientes={pendientes}
              para="abrirla"
              alCerrar={() => setHoja(null)}
              mismo={{
                texto: "Es el mismo grupo: ir a la mesa",
                accion: async () => {
                  esElMismoGrupo(pendientes.idSesion);
                  // La tarjeta puede no estar todavía en la lista (otro la abrió hace poco): primero se recarga.
                  if (!document.getElementById(`mesa-${pendientes.idSesion}`)) await cargar();
                  setHoja(null);
                  setIrA(pendientes.idSesion);
                },
              }}
              nuevo={{
                texto: "Es un grupo nuevo: cerrar la anterior y abrirla",
                accion: async () => {
                  await cerrarLaAnterior(numeroMesa, pendientes, false, actualizarPendientes);
                  const nueva = await abrirMesa(origen.idMesa);
                  reemplazarOAgregar(nueva);
                  setHoja({ tipo: "agregar", idSesion: nueva.idSesion });
                  void cargar();
                },
              }}
            />
          );
        })()}
    </div>
  );
}

const ESTADO: Record<EstadoSesion, string> = {
  ABIERTA: "Abierta",
  CUENTA_PEDIDA: "Cuenta pedida",
  CERRADA: "Cerrada",
};

function TarjetaMesa({
  mesa,
  alCambiar,
  alCerrar,
  alRecargar,
  alAgregarPersona,
  revisada,
  alPendientesDeAntes,
}: {
  mesa: MesaPersonal;
  alCambiar: (m: MesaPersonal) => void;
  alCerrar: (idSesion: number) => void;
  /** Abre "Agregar persona" (alguien sin celular). */
  alAgregarPersona: () => void;
  /** El mesero ya dijo "Es el mismo grupo" en esta sesión: confirmar no vuelve a preguntar. */
  revisada: boolean;
  /** Al confirmar, la mesa tenía pendientes de antes (409): abre la hoja para decidir. */
  alPendientesDeAntes: (pendientes: PendientesDeAntes, ids: number[], para: string) => void;
  /** Vuelve a traer las mesas: por ejemplo, si el monto que se veía ya cambió. */
  alRecargar: () => Promise<MesaPersonal[] | null>;
}) {
  const [ocupado, setOcupado] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // Al preguntar si se quita a alguien se guarda lo que el mesero ve en ese momento: el aviso muestra
  // eso, y eso se envía al servidor, aunque la actualización de cada 15 s traiga otros valores.
  const [preguntando, setPreguntando] = useState<"cerrar" | { id: number; visto: ComensalMesa } | null>(null);
  // Pedido cuya cancelación se está confirmando.
  const [cancelando, setCancelando] = useState<number | null>(null);
  // Lo que el servidor dijo que falta al intentar cerrar (409 CIERRE_CON_PENDIENTES), atado a la
  // versión de la mesa que se veía: con cualquier actualización (un pago, una entrega) deja de mostrarse,
  // porque ya puede no ser cierto. Es el respaldo: lo normal es que la vista ya sepa lo pendiente.
  const [cierre, setCierre] = useState<{ pendientes: PendientesDeCierre; mesa: MesaPersonal } | null>(null);
  const setPendientesCierre = (pendientes: PendientesDeCierre | null) => setCierre(pendientes ? { pendientes, mesa } : null);
  // Al preguntar por el cierre, lo pendiente que la vista ya conoce se muestra desde el primer toque y se
  // recalcula con cada actualización de la mesa. Después de un 409, si la mesa cambia, sigue la pregunta
  // con lo que la vista sabe ahora (hacer() ya limpió `preguntando` al volver del 409 sin error).
  const pendientesCierre =
    (cierre?.mesa === mesa ? cierre.pendientes : null) ?? (preguntando === "cerrar" || cierre ? pendientesConocidos(mesa) : null);
  function cancelarCierre() {
    setPendientesCierre(null);
    setPreguntando(null);
  }

  async function hacer(accion: () => Promise<void>) {
    setOcupado(true);
    setError(null);
    try {
      await accion();
      setPreguntando(null);
    } catch (e) {
      setError(e instanceof ErrorApi ? e.message : "No pudimos hacerlo. Intenta de nuevo.");
      // Un pago o un pedido que cambió en otra pantalla: se trae la mesa como está ahora.
      if (e instanceof ErrorApi && (e.status === 409 || e.status === 404) && e.codigo !== "MONTO_DESACTUALIZADO") void alRecargar();
    } finally {
      setOcupado(false);
    }
  }

  /**
   * Quita a alguien con lo que el mesero vio en el aviso. Si eso cambió (409), se traen las mesas y la
   * pregunta sigue abierta con lo nuevo; si la persona ya no está, se cierra sin error.
   */
  async function quitarConLoVisto(idComensal: number, visto: ComensalMesa) {
    try {
      alCambiar(await retirarComensal(mesa.idSesion, idComensal, visto));
    } catch (e) {
      if (!(e instanceof ErrorApi && e.codigo === "MONTO_DESACTUALIZADO")) throw e;
      const mesas = await alRecargar();
      if (!mesas) {
        // Sin las mesas nuevas no se puede mostrar lo actual: se cierra la pregunta con el error.
        setPreguntando(null);
        throw e;
      }
      const ahora = mesas.find((m) => m.idSesion === mesa.idSesion)?.comensales.find((x) => x.id === idComensal);
      if (!ahora) return;
      setPreguntando({ id: idComensal, visto: ahora });
      throw e;
    }
  }

  /**
   * Entregar o cancelar un pedido. Si ya cambió en otra pantalla (409), se traen las mesas y se cierra
   * la confirmación: lo que se ve pasa a ser lo de ahora, con el mensaje del error.
   */
  async function conPedidoAlDia(accion: () => Promise<MesaPersonal>): Promise<MesaPersonal> {
    try {
      return await accion();
    } catch (e) {
      if (e instanceof ErrorApi && (e.codigo === "ESTADO_DESACTUALIZADO" || e.codigo === "MESA_CERRADA")) {
        setCancelando(null);
        void alRecargar();
      }
      throw e;
    }
  }

  const pendientes = mesa.comensales.filter((c) => !c.confirmado);
  // Pagada, sin nada pendiente y sin nadie por confirmar: lo que sigue es cerrarla, y "Cerrar mesa" pasa a
  // ser la acción principal de la tarjeta (docs/diseno, "Acciones en listas del personal").
  const listaParaCerrar = mesa.cuenta.total > 0 && mesa.cuenta.pagada && mesa.porConfirmar === 0 && pendientesConocidos(mesa) === null;
  const estiloCerrar = listaParaCerrar ? "bg-ink text-on-ink" : "bg-surface";

  return (
    <li className="flex flex-col gap-4 rounded-lg border border-line p-5" aria-labelledby={`mesa-${mesa.idSesion}`}>
      <div className="flex items-baseline justify-between gap-3">
        <h2 id={`mesa-${mesa.idSesion}`} className="text-title">
          Mesa {mesa.numeroMesa}
        </h2>
        <span className="text-label">
          {mesa.porConfirmar > 0 ? `Por confirmar: ${mesa.porConfirmar}` : mesa.cuenta.pagada ? "Pagada" : ESTADO[mesa.estado]}
        </span>
      </div>

      <div className="flex flex-col gap-1 text-small text-ink-muted">
        <span>Se abrió {hace(mesa.abiertaEn)}</span>
        <span>Última actividad {hace(mesa.ultimaActividadEn)}</span>
      </div>

      {mesa.llamados.length > 0 && (
        <p className="flex items-start gap-3 text-small">
          <BellRing size={18} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
          {mesa.llamados.length === 1
            ? `${mesa.llamados[0].comensal} llamó.`
            : `${mesa.llamados.slice(0, -1).map((l) => l.comensal).join(", ")} y ${mesa.llamados.at(-1)!.comensal} llamaron.`}
        </p>
      )}

      {mesa.pedidosPorConfirmar > 0 && (
        <p className="flex items-start gap-3 text-body">
          <Clock size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
          {mesa.pedidosPorConfirmar === 1
            ? "1 pedido espera tu confirmación para llegar a la cocina."
            : `${mesa.pedidosPorConfirmar} pedidos esperan tu confirmación para llegar a la cocina.`}
        </p>
      )}

      {mesa.revisar && (
        <p className="flex items-start gap-3 text-body">
          <Clock size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
          Más de 2 horas sin actividad. Revisa si la mesa sigue ocupada.
        </p>
      )}

      <ul className="flex flex-col">
        {mesa.comensales.map((c) => {
          const visto = preguntando !== null && preguntando !== "cerrar" && preguntando.id === c.id ? preguntando.visto : null;
          const aviso = visto ? avisoAlQuitar(visto) : null;
          // Segunda confirmación (docs/diseno, "Acciones en listas del personal"). Si ya pidió algo, antes
          // se ve el monto y qué pasa con sus pedidos.
          const confirmacion = (
            <div className="flex gap-2">
              <button
                type="button"
                disabled={ocupado}
                onClick={() => hacer(async () => quitarConLoVisto(c.id, visto ?? c))}
                className="h-11 rounded-md bg-surface px-3 text-label"
              >
                Sí, quitar
              </button>
              <button type="button" onClick={() => setPreguntando(null)} className="h-11 rounded-md px-3 text-label text-ink-muted">
                No
              </button>
            </div>
          );
          return (
            <li key={c.id} className="flex flex-col gap-3 border-b border-line py-3 last:border-b-0">
              <div className="flex items-center gap-3">
                <Avatar nombre={c.nombre} color={colorFijo(c.orden)} />
                <div className="flex min-w-0 flex-1 flex-col">
                  <span className="truncate text-heading">{c.nombre}</span>
                  <span className="text-small text-ink-muted">{estadoDePersona(c)}</span>
                </div>
                {!visto && c.confirmado && mesa.estado === "ABIERTA" && (
                  <Link
                    href={rutaPedir(mesa.idSesion, c.id)}
                    aria-label={`Pedir para ${c.nombre}`}
                    className="flex h-11 shrink-0 items-center rounded-md bg-surface px-3 text-label"
                  >
                    Pedir
                  </Link>
                )}
                {!visto ? (
                  <button
                    type="button"
                    onClick={() => setPreguntando({ id: c.id, visto: c })}
                    aria-label={`Quitar a ${c.nombre}: no está en la mesa`}
                    className="h-11 rounded-md bg-surface px-3 text-label"
                  >
                    Quitar
                  </button>
                ) : (
                  aviso === null && confirmacion
                )}
              </div>
              {aviso !== null && (
                <div className="flex flex-col gap-3 rounded-md border border-line p-3">
                  <p className="text-body" role="status">
                    {aviso}
                  </p>
                  {confirmacion}
                </div>
              )}
            </li>
          );
        })}
      </ul>

      <button
        type="button"
        onClick={alAgregarPersona}
        className="flex h-11 items-center gap-2 self-start rounded-md bg-surface px-3 text-label"
      >
        <UserPlus size={20} strokeWidth={2} aria-hidden="true" />
        Agregar persona
      </button>

      {mesa.pedidos.length > 0 && (
        <section aria-labelledby={`cocina-${mesa.idSesion}`} className="flex flex-col gap-2">
          <h3 id={`cocina-${mesa.idSesion}`} className="text-heading">
            En la cocina
          </h3>
          <ul className="flex flex-col">
            {mesa.pedidos.map((pedido) => (
              <li key={pedido.id} className="flex flex-col gap-3 border-b border-line py-3 last:border-b-0">
                <div className="flex items-start gap-3">
                  <div className="flex min-w-0 flex-1 flex-col gap-1">
                    <span className="text-label">
                      {pedido.estado === "LISTO" ? "Listo para llevar" : textoDelEstado(pedido.estado, false)}
                      <span className="text-ink-muted">, de {pedido.comensal}</span>
                    </span>
                    <ul className="flex flex-col gap-1 text-small">
                      {pedido.lineas.map((linea, i) => (
                        <li key={i}>
                          {linea.cantidad} × {linea.producto}
                          <NotaItem nota={linea.nota} />
                        </li>
                      ))}
                    </ul>
                  </div>
                  {pedido.estado === "LISTO" ? (
                    <button
                      type="button"
                      disabled={ocupado}
                      onClick={() => hacer(async () => alCambiar(await conPedidoAlDia(() => entregarPedido(pedido.id))))}
                      className="h-11 rounded-md bg-ink px-3 text-label text-on-ink disabled:opacity-70"
                    >
                      Entregado
                    </button>
                  ) : (
                    // Si su parte ya está paga (o por confirmar), no se cancela: el cobro quedaría de más.
                    cancelando !== pedido.id &&
                    !mesa.cuenta.partes.some((p) => p.idComensal === pedido.idComensal && p.estado !== "SIN_PAGAR") && (
                      <button
                        type="button"
                        disabled={ocupado}
                        onClick={() => setCancelando(pedido.id)}
                        className="h-11 rounded-md bg-surface px-3 text-label"
                      >
                        Cancelar pedido
                      </button>
                    )
                  )}
                </div>
                {cancelando === pedido.id && (
                  <div className="flex flex-col gap-3 rounded-md border border-line p-3">
                    <p className="text-body" role="status">
                      ¿Cancelar el pedido de {pedido.comensal}? La cocina verá que se canceló.
                    </p>
                    <div className="flex gap-2">
                      <button
                        type="button"
                        disabled={ocupado}
                        onClick={() =>
                          hacer(async () => {
                            alCambiar(await conPedidoAlDia(() => cancelarPedido(pedido.id)));
                            setCancelando(null);
                          })
                        }
                        className="h-11 rounded-md bg-surface px-3 text-label"
                      >
                        Sí, cancelar
                      </button>
                      <button type="button" onClick={() => setCancelando(null)} className="h-11 rounded-md px-3 text-label text-ink-muted">
                        No
                      </button>
                    </div>
                  </div>
                )}
              </li>
            ))}
          </ul>
        </section>
      )}

      <CuentaDeMesa mesa={mesa} ocupado={ocupado} hacer={hacer} alCambiar={alCambiar} />

      {error && (
        <p role="alert" className="flex items-start gap-3 text-small text-danger">
          <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
          {error}
        </p>
      )}

      <div className="mt-auto flex flex-col gap-3">
        {/* Acción principal de la mesa: ink con on-ink (docs/diseno, "Acciones en listas del personal"). */}
        {pendientes.length > 0 && (
          <button
            type="button"
            disabled={ocupado}
            onClick={() =>
              hacer(async () => {
                const ids = pendientes.map((c) => c.id);
                try {
                  alCambiar(await confirmarComensales(mesa.idSesion, ids, revisada));
                } catch (e) {
                  // Más de 2 horas sin actividad y con algo pendiente: ¿es el mismo grupo o uno nuevo?
                  if (e instanceof ErrorApi && e.codigo === "PENDIENTES_DE_ANTES") {
                    alPendientesDeAntes(e.datos as PendientesDeAntes, ids, confirmarA(pendientes.map((c) => c.nombre)));
                    return;
                  }
                  throw e;
                }
              })
            }
            className="h-12 rounded-lg bg-ink px-4 text-label text-on-ink disabled:opacity-70"
          >
            {pendientes.length === 1 ? `Confirmar a ${pendientes[0].nombre}` : `Confirmar a los ${pendientes.length}`}
          </button>
        )}
        {pendientesCierre ? (
          <div className="flex flex-col gap-3 rounded-md border border-line p-3" role="status">
            <p className="text-body">La mesa {mesa.numeroMesa} tiene cosas pendientes:</p>
            <ListaDePendientes pendientes={pendientesCierre} />
            {/* La opción segura es la destacada y va primero; la que cierra con pendientes va en danger. */}
            <div className="flex flex-wrap gap-2">
              <button type="button" onClick={cancelarCierre} className="h-12 min-w-32 flex-1 rounded-lg bg-ink px-4 text-label text-on-ink">
                Cancelar
              </button>
              <button
                type="button"
                disabled={ocupado}
                onClick={() =>
                  hacer(async () => {
                    await cerrarMesa(mesa.idSesion, true);
                    alCerrar(mesa.idSesion);
                  })
                }
                className="inline-flex h-12 items-center justify-center gap-2 rounded-lg px-3 text-label whitespace-nowrap text-danger disabled:opacity-70"
              >
                <TriangleAlert size={20} strokeWidth={2} aria-hidden="true" className="shrink-0" />
                Cerrar de todos modos
              </button>
            </div>
          </div>
        ) : preguntando === "cerrar" ? (
          <div className="flex flex-col gap-2">
            <p className="text-body">¿Cerrar la mesa {mesa.numeroMesa}? Sus comensales ya no podrán pedir.</p>
            <div className="flex gap-2">
              <button
                type="button"
                disabled={ocupado}
                onClick={() =>
                  hacer(async () => {
                    try {
                      await cerrarMesa(mesa.idSesion);
                      alCerrar(mesa.idSesion);
                    } catch (e) {
                      // Con pendientes, el servidor no cierra: se muestran para decidir.
                      if (e instanceof ErrorApi && e.codigo === "CIERRE_CON_PENDIENTES") {
                        setPendientesCierre(e.datos as PendientesDeCierre);
                        return;
                      }
                      throw e;
                    }
                  })
                }
                className={`h-12 flex-1 rounded-lg px-4 text-label ${estiloCerrar}`}
              >
                Sí, cerrar
              </button>
              <button type="button" onClick={() => setPreguntando(null)} className="h-12 flex-1 rounded-lg px-4 text-label text-ink-muted">
                Cancelar
              </button>
            </div>
          </div>
        ) : (
          <button type="button" onClick={() => setPreguntando("cerrar")} className={`h-12 rounded-lg px-4 text-label ${estiloCerrar}`}>
            Cerrar mesa
          </button>
        )}
      </div>
    </li>
  );
}
