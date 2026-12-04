"use client";

import { Bell, CircleAlert, CircleCheck, Clock, Minus, Plus, ReceiptText } from "lucide-react";
import { useCallback, useEffect, useId, useMemo, useRef, useState } from "react";
import { Avatar, colorRelativo, type ColorComensal } from "@/components/Avatar";
import { Hoja } from "@/components/Hoja";
import { Logotipo } from "@/components/Logotipo";
import { NotaItem } from "@/components/NotaItem";
import { ErrorApi } from "@/lib/api";
import { formatearPesos } from "@/lib/formato";
import type { NegocioResumen } from "@/lib/mesa";
import { seccionActiva } from "@/lib/seccion-activa";
import { type Comprobacion } from "@/lib/en-vivo";
import { useEnVivo } from "@/lib/use-en-vivo";
import { HojaCuenta } from "./HojaCuenta";
import { HojaLlamado } from "./HojaLlamado";
import { IconoDelLlamado } from "./IconoDelLlamado";
import { cancelarLlamado, llamarAlMesero, recordarLlamado } from "@/lib/llamado";
import { estadoDelLlamado, llamadoActivo } from "@/lib/llamado-logica";
import {
  agregarAlCarrito,
  cambiarItem,
  estadoDelPedido,
  menuComensal,
  mesaComensal,
  pedir,
  quitarItem,
  type ItemMesa,
  type MenuComensal,
  type MesaComensal,
  type PersonaMesa,
  type ProductoMenu,
} from "@/lib/pedidos";

const CADA = 10_000;
const CADA_EN_VIVO = 60_000;

type Hojas =
  | null
  | { tipo: "producto"; producto: ProductoMenu; item?: ItemMesa }
  | { tipo: "pedido" }
  | { tipo: "mesa" }
  | { tipo: "cuenta" }
  | { tipo: "llamado" };

type Aviso = { texto: string; error: boolean } | null;

type Props = {
  negocio: NegocioResumen;
  numeroMesa: number;
  /** El lugar de la persona terminó (la quitaron, se cerró la mesa…): 401 de la API. */
  alTerminar: (error: ErrorApi) => void;
  /** "No soy yo": borra la cookie en este navegador. */
  alSalir: () => void;
};

/** El menú de la mesa: elegir, ver lo que elige cada uno y "Pedir". Docs: docs/diseno, "Patrones del menú del cliente". */
export function MenuMesa({ negocio, numeroMesa, alTerminar, alSalir }: Props) {
  const [menu, setMenu] = useState<MenuComensal | null>(null);
  const [mesa, setMesa] = useState<MesaComensal | null>(null);
  const [hoja, setHoja] = useState<Hojas>(null);
  // El error de la hoja de la campana: se muestra dentro de ella.
  const [errorLlamado, setErrorLlamado] = useState<string | null>(null);
  const [aviso, setAviso] = useState<Aviso>(null);
  const [ocupado, setOcupado] = useState(false);
  const [sinCarga, setSinCarga] = useState(false);
  // Cuenta los cambios del carrito: una actualización que empezó antes de un cambio llega con datos
  // viejos y no debe pisar la respuesta del cambio.
  const cambios = useRef(0);
  const terminar = useRef(alTerminar);
  useEffect(() => {
    terminar.current = alTerminar;
  });

  const manejarError = useCallback((e: unknown) => {
    if (e instanceof ErrorApi && e.status === 401) {
      terminar.current(e);
      return;
    }
    setAviso({ texto: e instanceof ErrorApi ? e.message : "No pudimos hacerlo. Intenta de nuevo.", error: true });
  }, []);

  const montado = useRef(true);

  /** Trae la mesa. "terminar" si el lugar terminó (401): ya se mostró la pantalla final. */
  const cargarMesa = useCallback(async (): Promise<Comprobacion> => {
    const visto = cambios.current;
    try {
      const m = await mesaComensal();
      if (montado.current && visto === cambios.current) setMesa(m);
      return "seguir";
    } catch (e) {
      if (e instanceof ErrorApi && e.status === 401) {
        if (montado.current) terminar.current(e);
        return "terminar";
      }
      if (montado.current) setSinCarga(true);
      return "seguir";
    }
  }, []);

  const cargarMenu = useCallback(async () => {
    try {
      const m = await menuComensal();
      if (montado.current) {
        setMenu(m);
        setSinCarga(false);
      }
    } catch (e) {
      if (!montado.current) return;
      if (e instanceof ErrorApi && e.status === 401) terminar.current(e);
      else setSinCarga(true);
    }
  }, []);

  const cargarTodo = useCallback(() => {
    void cargarMenu();
    void cargarMesa();
  }, [cargarMenu, cargarMesa]);

  // Tiempo real: un aviso de la mesa recarga la mesa; al (re)conectar se recarga todo. Si la conexión
  // falla, se consulta la mesa: un 401 muestra la pantalla final y no se reintenta (lib/en-vivo.ts).
  const enVivo = useEnVivo("/api/comensal/eventos", {
    eventos: ["mesa"],
    alCambio: () => void cargarMesa(),
    alConectar: cargarTodo,
    comprobar: cargarMesa,
  });

  useEffect(() => {
    montado.current = true;
    // Carga inicial desde la API: los setState ocurren después del await, no durante el efecto.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    cargarTodo();
    return () => {
      montado.current = false;
    };
  }, [cargarTodo]);

  // Actualización periódica: cada 10 s sin conexión en vivo; con ella, cada minuto, de respaldo (los
  // agotados y los cambios de precio todavía no avisan). Con la pestaña oculta, nada.
  useEffect(() => {
    const intervalo = window.setInterval(() => {
      if (document.visibilityState === "visible") cargarTodo();
    }, enVivo === "en-vivo" ? CADA_EN_VIVO : CADA);
    return () => window.clearInterval(intervalo);
  }, [enVivo, cargarTodo]);

  useEffect(() => {
    if (!aviso) return;
    const t = window.setTimeout(() => setAviso(null), 6000);
    return () => window.clearTimeout(t);
  }, [aviso]);

  /**
   * Llamar, recordar o cancelar desde la hoja de la campana. Los errores se ven en la hoja, junto al
   * botón (no en el pie, que queda detrás). Si el servidor pide esperar (LLAMADO_RECIENTE), no es un
   * error: se trae la mesa y la hoja muestra la cuenta regresiva.
   */
  async function hacerEnLaHoja(accion: () => Promise<MesaComensal>, exito?: string) {
    setOcupado(true);
    setErrorLlamado(null);
    cambios.current++;
    try {
      const nueva = await accion();
      cambios.current++;
      setMesa(nueva);
      setHoja(null);
      if (exito) setAviso({ texto: exito, error: false });
    } catch (e) {
      if (e instanceof ErrorApi && e.status === 401) {
        terminar.current(e);
        return;
      }
      if (e instanceof ErrorApi && e.status === 409) void cargarMesa();
      if (!(e instanceof ErrorApi && e.codigo === "LLAMADO_RECIENTE")) {
        setErrorLlamado(e instanceof ErrorApi ? e.message : "No pudimos llamar al mesero. Revisa tu conexión e intenta de nuevo.");
      }
    } finally {
      setOcupado(false);
    }
  }

  async function hacer(accion: () => Promise<MesaComensal>, exito?: string) {
    setOcupado(true);
    cambios.current++;
    try {
      const nueva = await accion();
      // También al terminar: lo que se pidió mientras tanto ya viene viejo.
      cambios.current++;
      setMesa(nueva);
      if (exito) setAviso({ texto: exito, error: false });
      return true;
    } catch (e) {
      manejarError(e);
      // Un producto que se agotó: se recarga la mesa para marcarlo en el carrito.
      if (e instanceof ErrorApi && e.codigo === "PRODUCTO_NO_DISPONIBLE") {
        mesaComensal().then(setMesa).catch(() => undefined);
        menuComensal().then(setMenu).catch(() => undefined);
      }
      return false;
    } finally {
      setOcupado(false);
    }
  }

  const yo = mesa?.personas.find((p) => p.id === mesa.idYo) ?? null;
  // Los demás, incluido quien ya no está pero pidió algo (sale en "La mesa"; el color no cambia).
  const otros = useMemo(() => mesa?.personas.filter((p) => p.id !== mesa.idYo) ?? [], [mesa]);
  const enLaMesa = useMemo(() => otros.filter((p) => !p.retirado), [otros]);
  const colorDe = useCallback(
    (persona: PersonaMesa): ColorComensal => colorRelativo(persona.id === mesa?.idYo, otros.indexOf(persona)),
    [mesa?.idYo, otros],
  );
  const abierta = mesa?.estado === "ABIERTA";
  // Un pago ya cubre la propia parte: no se pide más ni se ofrece "Pagar mi parte" (PARTE_PAGADA).
  const cubierta = mesa !== null && mesa.miParte !== "SIN_PAGAR";

  if (!menu || !mesa || !yo) {
    return (
      <main className="flex flex-1 items-center justify-center px-5 py-6">
        <p className="text-small text-ink-muted text-center" role="status">
          {sinCarga ? "No pudimos cargar el menú. Lo intentamos de nuevo en unos segundos." : "Cargando el menú…"}
        </p>
      </main>
    );
  }

  return (
    <div data-theme={negocio.tema} className="flex flex-1 flex-col bg-ground text-ink">
      {/* Franja del área segura de arriba (barra de estado del iPhone): el menú no se ve pasar por detrás. */}
      <div aria-hidden="true" className="pointer-events-none fixed inset-x-0 top-0 z-20 h-[env(safe-area-inset-top,0px)] bg-ground" />
      <div className="mx-auto flex w-full max-w-[480px] flex-1 flex-col pb-44">
        <header className="flex items-start justify-between gap-3 px-5 pt-3">
          <Logotipo />
          <div className="flex flex-col items-end text-right text-small text-ink-muted">
            <span>
              {negocio.nombre}, mesa {numeroMesa}
            </span>
            {negocio.demo && <span>Demo</span>}
          </div>
        </header>

        {/* Compacto: en el celular, el primer producto tiene que verse sin hacer scroll. */}
        <section className="flex flex-col gap-3 px-5 pt-4" aria-labelledby="saludo">
          <h1 id="saludo" className="text-title">
            ¿Qué pide el parche?
          </h1>
          <ul className="sin-barra -mx-5 flex gap-4 overflow-x-auto px-5" aria-label="Quiénes están en la mesa">
            {[yo, ...enLaMesa].map((p) => (
              <li key={p.id} className="flex max-w-40 shrink-0 items-center gap-2">
                {/* La inicial, como los demás: "(tú)" ya va en el nombre y el color accent lo marca. */}
                <Avatar nombre={p.nombre} color={colorDe(p)} tamano="sm" />
                <span className="truncate text-small text-ink-muted">{p.id === yo.id ? `${p.nombre} (tú)` : p.nombre}</span>
              </li>
            ))}
          </ul>
          {!abierta ? (
            <Nota icono="cuenta">La cuenta ya se pidió. Si quieren pedir algo más, llama al mesero.</Nota>
          ) : (
            !mesa.yoConfirmado && (
              <Nota icono="espera">Tus pedidos llegan a la cocina cuando el mesero confirme que estás en la mesa.</Nota>
            )
          )}
        </section>

        <Categorias menu={menu}>
          {(categoria) => (
            <ul className="flex flex-col">
              {categoria.productos.map((producto) => (
                <FilaProducto
                  key={producto.id}
                  producto={producto}
                  mesa={mesa}
                  colorDe={colorDe}
                  puedePedir={abierta}
                  ocupado={ocupado}
                  alAbrir={() => setHoja({ tipo: "producto", producto })}
                  alAgregar={() => hacer(() => agregarAlCarrito(producto.id, 1, null))}
                  alVerMiPedido={() => setHoja({ tipo: "pedido" })}
                />
              ))}
            </ul>
          )}
        </Categorias>
      </div>

      <footer className="fixed inset-x-0 bottom-0 z-20 border-t border-line bg-ground pt-4 pb-segura">
        <div className="mx-auto flex w-full max-w-[480px] flex-col gap-3 px-5">
          <div aria-live="polite" className="min-h-0">
            {aviso && (
              <p className={`flex items-start gap-2 text-small ${aviso.error ? "text-danger" : "text-ink"}`}>
                {aviso.error && <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="shrink-0" />}
                {aviso.texto}
              </p>
            )}
          </div>
          <p className="text-small text-ink-muted">Pedido en la mesa: {formatearPesos(mesa.totalMesa)}</p>
          {cubierta && (
            <p className="flex items-center gap-2 text-small text-ink">
              {mesa.miParte === "PAGADO" ? (
                <CircleCheck size={18} strokeWidth={2} aria-hidden="true" className="shrink-0" />
              ) : (
                <Clock size={18} strokeWidth={2} aria-hidden="true" className="shrink-0" />
              )}
              {mesa.miParte === "PAGADO" ? "Tu parte está paga" : "Tu pago está por confirmar"}
            </p>
          )}
          {mesa.miLlamado && (
            <p className="flex items-center gap-2 text-small text-ink">
              <IconoDelLlamado estado={mesa.miLlamado.estado} tamano={18} />
              {estadoDelLlamado(mesa.miLlamado)}
            </p>
          )}
          <div className="flex gap-3">
            <button
              type="button"
              onClick={() => setHoja({ tipo: "mesa" })}
              className={`h-14 rounded-lg bg-surface px-4 text-label text-ink ${yo.carrito.length > 0 && abierta && !cubierta ? "shrink-0" : "flex-1"}`}
            >
              La mesa
            </button>
            {/* Llamar al mesero: secundario, sin accent (docs/diseno, "Llamar al mesero"). */}
            <button
              type="button"
              onClick={() => {
                setErrorLlamado(null);
                setHoja({ tipo: "llamado" });
              }}
              aria-label={llamadoActivo(mesa.miLlamado) ? `Llamar al mesero. ${estadoDelLlamado(mesa.miLlamado)}` : "Llamar al mesero"}
              className="relative flex size-14 shrink-0 items-center justify-center rounded-lg bg-surface text-ink"
            >
              <Bell size={22} strokeWidth={2} aria-hidden="true" />
              {llamadoActivo(mesa.miLlamado) && (
                <span aria-hidden="true" className="absolute top-2.5 right-2.5 size-2.5 rounded-full bg-ink" />
              )}
            </button>
            {cubierta ? (
              // Con la parte cubierta no se ofrece pagar; las partes de otros se cubren desde la cuenta.
              <button
                type="button"
                onClick={() => setHoja({ tipo: "cuenta" })}
                className="h-14 flex-1 rounded-lg bg-surface px-4 text-label text-ink"
              >
                Ver la cuenta
              </button>
            ) : yo.carrito.length > 0 && abierta ? (
              <button
                type="button"
                onClick={() => setHoja({ tipo: "pedido" })}
                className="flex h-14 flex-1 items-center justify-between rounded-lg bg-accent px-4 text-label text-on-accent"
              >
                <span>Pedir</span>
                <span>{formatearPesos(yo.totalCarrito)}</span>
              </button>
            ) : (
              // Sin carrito, la cuenta; con la cuenta pedida, pagar es lo principal (docs/diseno, "La cuenta y el pago").
              <button
                type="button"
                onClick={() => setHoja({ tipo: "cuenta" })}
                className={`h-14 flex-1 rounded-lg px-4 text-label ${abierta ? "bg-surface text-ink" : "bg-accent text-on-accent"}`}
              >
                {abierta ? "La cuenta" : "Pagar mi parte"}
              </button>
            )}
          </div>
        </div>
      </footer>

      {hoja?.tipo === "llamado" && (
        <HojaLlamado
          llamado={mesa.miLlamado}
          segundosParaLlamar={mesa.segundosParaLlamar}
          version={mesa}
          ocupado={ocupado}
          error={errorLlamado}
          alCerrar={() => {
            setErrorLlamado(null);
            setHoja(null);
          }}
          alLlamar={(motivo) => void hacerEnLaHoja(() => llamarAlMesero(motivo))}
          alRecordar={() => void hacerEnLaHoja(() => recordarLlamado(), "Le recordamos al mesero.")}
          alCancelar={() => void hacerEnLaHoja(() => cancelarLlamado())}
        />
      )}

      {hoja?.tipo === "producto" && (
        <HojaProducto
          producto={hoja.producto}
          item={hoja.item}
          ocupado={ocupado}
          alCerrar={() => setHoja(hoja.item ? { tipo: "pedido" } : null)}
          alGuardar={async (cantidad, nota) => {
            const ok = await hacer(
              () => (hoja.item ? cambiarItem(hoja.item.id, cantidad, nota) : agregarAlCarrito(hoja.producto.id, cantidad, nota)),
              hoja.item ? undefined : `Agregaste ${hoja.producto.nombre} a tu carrito.`,
            );
            if (ok) setHoja(hoja.item ? { tipo: "pedido" } : null);
          }}
          alQuitar={
            hoja.item
              ? async () => {
                  const item = hoja.item!;
                  if (await hacer(() => quitarItem(item.id))) setHoja({ tipo: "pedido" });
                }
              : undefined
          }
        />
      )}

      {hoja?.tipo === "pedido" && (
        <HojaMiPedido
          yo={yo}
          confirmado={mesa.yoConfirmado}
          ocupado={ocupado}
          productos={menu}
          alCerrar={() => setHoja(null)}
          alCambiar={(item, producto) => setHoja({ tipo: "producto", producto, item })}
          alQuitar={(item) => hacer(() => quitarItem(item.id))}
          alPedir={async () => {
            const ok = await hacer(
              pedir,
              mesa.yoConfirmado
                ? "Listo, tu pedido va para la cocina."
                : "Tu pedido está guardado. Llega a la cocina cuando el mesero confirme que estás en la mesa.",
            );
            if (ok) setHoja(null);
          }}
        />
      )}

      {hoja?.tipo === "mesa" && (
        <HojaLaMesa
          mesa={mesa}
          yo={yo}
          otros={otros}
          colorDe={colorDe}
          alCerrar={() => setHoja(null)}
          alSalir={alSalir}
          alVerCuenta={() => setHoja({ tipo: "cuenta" })}
        />
      )}

      {hoja?.tipo === "cuenta" && (
        <HojaCuenta
          version={mesa}
          confirmado={mesa.yoConfirmado}
          colorDe={(idComensal) => {
            const persona = mesa.personas.find((p) => p.id === idComensal);
            return persona ? colorDe(persona) : "comensal-2";
          }}
          alCerrar={() => setHoja(null)}
          alTerminar={(e) => terminar.current(e)}
        />
      )}
    </div>
  );
}

// -----------------------------------------------------------------------------------------------
// Categorías: chips fijos arriba y una sección por categoría

function Categorias({
  menu,
  children,
}: {
  menu: MenuComensal;
  children: (categoria: MenuComensal["categorias"][number]) => React.ReactNode;
}) {
  const [activa, setActiva] = useState(menu.categorias[0]?.id ?? 0);
  const fila = useRef<HTMLUListElement>(null);
  const id = useId();

  // Al tocar un chip, ese queda activo mientras dura el scroll animado (si no, una sección corta del
  // final cedería el chip a la última). Se suelta cuando el scroll se detiene. "destino" es hasta dónde
  // lleva ese chip (limitado al final de la página): si la página quedó ahí, el chip tocado se mantiene.
  const porChip = useRef<{ destino: number } | null>(null);
  const soltar = useRef<number | undefined>(undefined);
  const liberar = useRef<() => void>(() => (porChip.current = null));

  // El chip seleccionado sigue a la sección que se está leyendo (lib/seccion-activa.ts): la última
  // que cruzó la línea bajo los chips y, al llegar al final de la página, la última del menú.
  useEffect(() => {
    let cuadro = 0;
    const calcular = () => {
      cuadro = 0;
      const secciones = [...document.querySelectorAll<HTMLElement>(`[data-menu="${id}"]`)];
      const chips = fila.current?.parentElement?.getBoundingClientRect();
      if (secciones.length === 0 || !chips) return;
      const raiz = document.documentElement;
      const indice = seccionActiva({
        tops: secciones.map((s) => s.getBoundingClientRect().top),
        alto: window.innerHeight,
        restante: raiz.scrollHeight - window.innerHeight - window.scrollY,
        maximo: raiz.scrollHeight - window.innerHeight,
        linea: chips.bottom + 32,
      });
      setActiva(Number(secciones[indice].getAttribute("data-categoria")));
    };
    const alMover = () => {
      if (porChip.current !== null) {
        window.clearTimeout(soltar.current);
        soltar.current = window.setTimeout(liberar.current, 150);
        return;
      }
      if (!cuadro) cuadro = window.requestAnimationFrame(calcular);
    };
    // Al soltar el chip tocado: si la página quedó donde la llevó el chip, se mantiene (aunque sea una
    // sección corta del final). Si la persona siguió desplazándose, el chip es el de lo que se ve.
    liberar.current = () => {
      const llego = porChip.current !== null && Math.abs(window.scrollY - porChip.current.destino) <= 2;
      porChip.current = null;
      if (!llego && !cuadro) cuadro = window.requestAnimationFrame(calcular);
    };
    if (porChip.current === null) calcular();
    window.addEventListener("scroll", alMover, { passive: true });
    window.addEventListener("resize", alMover);
    return () => {
      window.removeEventListener("scroll", alMover);
      window.removeEventListener("resize", alMover);
      window.cancelAnimationFrame(cuadro);
      window.clearTimeout(soltar.current);
    };
    // Sin "menu": se refresca cada 10 s con un objeto nuevo, y volver a correr esto recalcularía el chip
    // en medio del scroll de un chip tocado. Las secciones se buscan en la página en cada cálculo.
  }, [id]);

  // El chip activo siempre a la vista dentro de la fila, con el mismo margen lateral que los
  // productos. Sin scrollIntoView: alinea el chip contra el borde (ignora el padding de la fila) y en
  // Safari además puede mover la página.
  useEffect(() => {
    const ul = fila.current;
    const chip = ul?.querySelector<HTMLElement>(`[data-chip="${activa}"]`);
    if (!ul || !chip) return;
    const margen = parseFloat(getComputedStyle(ul).paddingLeft) || 0;
    const izquierda = chip.offsetLeft - ul.offsetLeft;
    const derecha = izquierda + chip.offsetWidth;
    if (izquierda - margen < ul.scrollLeft) {
      ul.scrollTo({ left: izquierda - margen, behavior: "smooth" });
    } else if (derecha + margen > ul.scrollLeft + ul.clientWidth) {
      ul.scrollTo({ left: derecha + margen - ul.clientWidth, behavior: "smooth" });
    }
  }, [activa]);

  return (
    <>
      <nav aria-label="Categorías" className="sticky top-[env(safe-area-inset-top,0px)] z-10 mt-2 bg-ground py-3">
        {/* Margen final con un espacio vacío (w-3 + gap-2 = space-5): Safari no cuenta el padding final
            de una fila flex con scroll, y el último chip quedaría pegado al borde. */}
        <ul ref={fila} className="sin-barra flex gap-2 overflow-x-auto pl-5 after:w-3 after:shrink-0 after:content-['']">
          {menu.categorias.map((c) => (
            <li key={c.id}>
              <button
                type="button"
                data-chip={c.id}
                aria-current={c.id === activa ? "true" : undefined}
                onClick={() => {
                  const seccion = document.getElementById(`${id}-${c.id}`);
                  if (!seccion) return;
                  setActiva(c.id);
                  const margen = parseFloat(getComputedStyle(seccion).scrollMarginTop) || 0;
                  const maximo = document.documentElement.scrollHeight - window.innerHeight;
                  const destino = seccion.getBoundingClientRect().top + window.scrollY - margen;
                  porChip.current = { destino: Math.round(Math.min(Math.max(0, destino), maximo)) };
                  // Si no hay a dónde desplazarse (ya está ahí), no llega ningún scroll que lo suelte.
                  window.clearTimeout(soltar.current);
                  soltar.current = window.setTimeout(() => liberar.current(), 600);
                  seccion.scrollIntoView({ behavior: "smooth", block: "start" });
                }}
                className={`h-11 whitespace-nowrap rounded-md px-4 text-label ${
                  c.id === activa ? "bg-ink text-on-ink" : "bg-surface text-ink"
                }`}
              >
                {c.nombre}
              </button>
            </li>
          ))}
        </ul>
      </nav>
      {menu.categorias.map((c) => (
        <section
          key={c.id}
          id={`${id}-${c.id}`}
          data-menu={id}
          data-categoria={c.id}
          aria-labelledby={`${id}-${c.id}-titulo`}
          className="flex scroll-mt-20 flex-col gap-1 px-5 pt-4"
        >
          <h2 id={`${id}-${c.id}-titulo`} className="text-title">
            {c.nombre}
          </h2>
          {children(c)}
        </section>
      ))}
    </>
  );
}

// -----------------------------------------------------------------------------------------------
// Un producto del menú

function FilaProducto({
  producto,
  mesa,
  colorDe,
  puedePedir,
  ocupado,
  alAbrir,
  alAgregar,
  alVerMiPedido,
}: {
  producto: ProductoMenu;
  mesa: MesaComensal;
  colorDe: (p: PersonaMesa) => ColorComensal;
  puedePedir: boolean;
  ocupado: boolean;
  alAbrir: () => void;
  alAgregar: () => void;
  alVerMiPedido: () => void;
}) {
  const miCarrito = mesa.personas
    .find((p) => p.id === mesa.idYo)
    ?.carrito.filter((i) => i.idProducto === producto.id)
    .reduce((suma, i) => suma + i.cantidad, 0) ?? 0;
  // Quiénes lo eligieron o lo pidieron (sin contar el carrito propio, que va a la derecha).
  const quienes = mesa.personas
    .map((p) => {
      const enCarrito = p.id === mesa.idYo ? 0 : p.carrito.filter((i) => i.idProducto === producto.id).reduce((s, i) => s + i.cantidad, 0);
      const pedidos = p.pedidos
        .filter((pe) => pe.estado !== "CANCELADO")
        .flatMap((pe) => pe.items)
        .filter((i) => i.idProducto === producto.id)
        .reduce((s, i) => s + i.cantidad, 0);
      return { persona: p, cantidad: enCarrito + pedidos };
    })
    .filter((q) => q.cantidad > 0);

  return (
    <li className="flex items-center gap-3 border-b border-line py-4 last:border-b-0">
      <button
        type="button"
        onClick={alAbrir}
        disabled={!producto.disponible || !puedePedir}
        className="flex min-w-0 flex-1 flex-col items-start gap-1 text-left"
      >
        <span className={`text-heading ${producto.disponible ? "" : "text-ink-muted"}`}>{producto.nombre}</span>
        <span className="text-small text-ink-muted">{producto.disponible ? formatearPesos(producto.precio) : "Agotado"}</span>
        {quienes.length > 0 && (
          <span className="flex flex-wrap gap-2">
            {quienes.map(({ persona, cantidad }) => (
              <span key={persona.id} className="flex items-center gap-1 text-small text-ink-muted">
                <MiniAvatar nombre={persona.nombre} color={colorDe(persona)} esYo={persona.id === mesa.idYo} />
                <span>
                  <span className="sr-only">{persona.id === mesa.idYo ? "Tú pediste" : `${persona.nombre}:`} </span>
                  {cantidad}
                </span>
              </span>
            ))}
          </span>
        )}
      </button>
      {producto.disponible && puedePedir && (
        miCarrito > 0 ? (
          <button
            type="button"
            onClick={alVerMiPedido}
            aria-label={`${miCarrito} de ${producto.nombre} en tu carrito. Ver tu pedido`}
            className="flex size-11 shrink-0 items-center justify-center rounded-md bg-accent text-label text-on-accent"
          >
            {miCarrito}
          </button>
        ) : (
          <button
            type="button"
            onClick={alAgregar}
            disabled={ocupado}
            aria-label={`Agregar ${producto.nombre}`}
            className="flex size-11 shrink-0 items-center justify-center rounded-md bg-surface text-ink"
          >
            <Plus size={20} strokeWidth={2} aria-hidden="true" />
          </button>
        )
      )}
    </li>
  );
}

const RELLENO: Record<ColorComensal, string> = {
  accent: "bg-accent",
  "comensal-2": "bg-comensal-2",
  "comensal-3": "bg-comensal-3",
};

function MiniAvatar({ nombre, color, esYo }: { nombre: string; color: ColorComensal; esYo: boolean }) {
  return (
    <span
      aria-hidden="true"
      title={nombre}
      className={`flex h-6 min-w-6 items-center justify-center rounded-pill px-1 text-small text-on-accent ${RELLENO[color]}`}
    >
      {esYo ? "Tú" : nombre.trim()[0]?.toLocaleUpperCase("es-CO")}
    </span>
  );
}

// -----------------------------------------------------------------------------------------------
// Hojas

function HojaProducto({
  producto,
  item,
  ocupado,
  alCerrar,
  alGuardar,
  alQuitar,
}: {
  producto: ProductoMenu;
  item?: ItemMesa;
  ocupado: boolean;
  alCerrar: () => void;
  alGuardar: (cantidad: number, nota: string | null) => void;
  alQuitar?: () => void;
}) {
  const id = useId();
  const [cantidad, setCantidad] = useState(item?.cantidad ?? 1);
  const [nota, setNota] = useState(item?.nota ?? "");
  const total = producto.precio * cantidad;

  return (
    <Hoja
      titulo={producto.nombre}
      alCerrar={alCerrar}
      pie={
        <div className="flex flex-col gap-3">
          <button
            type="button"
            disabled={ocupado}
            onClick={() => alGuardar(cantidad, nota.trim() ? nota.trim() : null)}
            className="flex h-14 w-full items-center justify-between rounded-lg bg-accent px-4 text-label text-on-accent disabled:opacity-70"
          >
            <span>{item ? "Guardar cambios" : "Agregar"}</span>
            <span>{formatearPesos(total)}</span>
          </button>
          {alQuitar && (
            <button type="button" disabled={ocupado} onClick={alQuitar} className="h-12 w-full rounded-lg bg-surface px-4 text-label">
              Quitar del carrito
            </button>
          )}
        </div>
      }
    >
      <div className="flex flex-col gap-5">
        {producto.descripcion && <p className="text-body text-ink-muted">{producto.descripcion}</p>}
        <p className="text-heading">{formatearPesos(producto.precio)}</p>

        <div className="flex items-center gap-4">
          <span className="text-label" id={`${id}-cantidad`}>
            Cantidad
          </span>
          <div className="flex items-center gap-3" role="group" aria-labelledby={`${id}-cantidad`}>
            <button
              type="button"
              onClick={() => setCantidad((c) => Math.max(1, c - 1))}
              disabled={cantidad <= 1}
              aria-label="Uno menos"
              className="flex size-11 items-center justify-center rounded-md bg-surface disabled:opacity-50"
            >
              <Minus size={20} strokeWidth={2} aria-hidden="true" />
            </button>
            <span className="w-8 text-center text-heading" aria-live="polite">
              {cantidad}
            </span>
            <button
              type="button"
              onClick={() => setCantidad((c) => Math.min(50, c + 1))}
              disabled={cantidad >= 50}
              aria-label="Uno más"
              className="flex size-11 items-center justify-center rounded-md bg-surface disabled:opacity-50"
            >
              <Plus size={20} strokeWidth={2} aria-hidden="true" />
            </button>
          </div>
        </div>

        <div className="flex flex-col gap-2">
          <label htmlFor={`${id}-nota`} className="text-label">
            ¿Algo especial?
          </label>
          <input
            id={`${id}-nota`}
            value={nota}
            onChange={(e) => setNota(e.target.value)}
            maxLength={140}
            placeholder="Ej.: sin cebolla, poco azúcar"
            className="h-12 w-full rounded-md border border-line bg-surface px-4 text-body text-ink"
          />
        </div>
      </div>
    </Hoja>
  );
}

function HojaMiPedido({
  yo,
  confirmado,
  ocupado,
  productos,
  alCerrar,
  alCambiar,
  alQuitar,
  alPedir,
}: {
  yo: PersonaMesa;
  confirmado: boolean;
  ocupado: boolean;
  productos: MenuComensal;
  alCerrar: () => void;
  alCambiar: (item: ItemMesa, producto: ProductoMenu) => void;
  alQuitar: (item: ItemMesa) => void;
  alPedir: () => void;
}) {
  const porId = new Map(productos.categorias.flatMap((c) => c.productos).map((p) => [p.id, p]));
  const agotados = yo.carrito.filter((i) => !i.disponible).length;

  return (
    <Hoja
      titulo="Tu pedido"
      alCerrar={alCerrar}
      pie={
        yo.carrito.length > 0 ? (
          <div className="flex flex-col gap-3">
            {!confirmado && (
              <p className="text-small text-ink-muted">Llega a la cocina cuando el mesero confirme que estás en la mesa.</p>
            )}
            <button
              type="button"
              disabled={ocupado || agotados > 0}
              onClick={alPedir}
              className="flex h-14 w-full items-center justify-between rounded-lg bg-accent px-4 text-label text-on-accent disabled:opacity-70"
            >
              <span>{ocupado ? "Pidiendo…" : "Pedir"}</span>
              <span>{formatearPesos(yo.totalCarrito)}</span>
            </button>
          </div>
        ) : undefined
      }
    >
      {yo.carrito.length === 0 ? (
        <p className="text-body text-ink-muted">Tu carrito está vacío. Agrega algo del menú.</p>
      ) : (
        <ul className="flex flex-col">
          {yo.carrito.map((item) => {
            const producto = porId.get(item.idProducto);
            return (
              <li key={item.id} className="flex flex-col gap-2 border-b border-line py-4 last:border-b-0">
                <div className="flex items-start justify-between gap-3">
                  <div className="flex min-w-0 flex-col gap-1">
                    <span className="text-heading">
                      {item.cantidad} × {item.nombre}
                    </span>
                    <NotaItem nota={item.nota} />
                  </div>
                  <span className="text-label">{formatearPesos(item.subtotal)}</span>
                </div>
                {!item.disponible && (
                  <p className="flex items-center gap-2 text-small text-danger">
                    <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="shrink-0" />
                    Ya no está disponible. Quítalo para poder pedir.
                  </p>
                )}
                <div className="flex gap-2">
                  {item.disponible && producto && (
                    <button type="button" onClick={() => alCambiar(item, producto)} className="h-11 rounded-md bg-surface px-3 text-label">
                      Cambiar
                    </button>
                  )}
                  <button
                    type="button"
                    disabled={ocupado}
                    onClick={() => alQuitar(item)}
                    aria-label={`Quitar ${item.nombre} del carrito`}
                    className="h-11 rounded-md bg-surface px-3 text-label"
                  >
                    Quitar
                  </button>
                </div>
              </li>
            );
          })}
        </ul>
      )}
    </Hoja>
  );
}

function HojaLaMesa({
  mesa,
  yo,
  otros,
  colorDe,
  alCerrar,
  alSalir,
  alVerCuenta,
}: {
  mesa: MesaComensal;
  yo: PersonaMesa;
  otros: PersonaMesa[];
  colorDe: (p: PersonaMesa) => ColorComensal;
  alCerrar: () => void;
  alSalir: () => void;
  alVerCuenta: () => void;
}) {
  return (
    <Hoja titulo="La mesa" alCerrar={alCerrar}>
      <div className="flex flex-col gap-6">
        {[yo, ...otros].map((persona) => (
          <section key={persona.id} className="flex flex-col gap-3" aria-label={persona.nombre}>
            <div className="flex items-center gap-3">
              {/* La inicial, como en el saludo: el nombre ya dice "(tú)" (docs/diseno, "Saludo"). */}
              <Avatar nombre={persona.nombre} color={colorDe(persona)} />
              <div className="flex min-w-0 flex-1 flex-col">
                <span className="truncate text-heading">{persona.id === yo.id ? `${persona.nombre} (tú)` : persona.nombre}</span>
                <span className="text-small text-ink-muted">
                  {persona.retirado ? "Ya no está en la mesa. " : ""}Pedido: {formatearPesos(persona.totalPedido)}
                </span>
              </div>
            </div>

            {persona.pedidos.map((pedido) => (
              <div key={pedido.id} className="flex flex-col gap-1 rounded-md bg-surface p-3">
                <span className="text-label">{estadoDelPedido(pedido)}</span>
                <Lineas items={pedido.items} tachado={pedido.estado === "CANCELADO"} />
              </div>
            ))}

            {persona.carrito.length > 0 && (
              <div className="flex flex-col gap-1 rounded-md border border-line p-3">
                <span className="text-label text-ink-muted">Eligiendo</span>
                <Lineas items={persona.carrito} />
              </div>
            )}

            {persona.pedidos.length === 0 && persona.carrito.length === 0 && (
              <p className="text-small text-ink-muted">Todavía no ha elegido nada.</p>
            )}
          </section>
        ))}
        <p className="border-t border-line pt-4 text-heading">Pedido en la mesa: {formatearPesos(mesa.totalMesa)}</p>
        <button type="button" onClick={alVerCuenta} className="h-12 rounded-lg bg-surface px-4 text-label">
          Ver la cuenta
        </button>
        <button type="button" onClick={alSalir} className="h-12 self-start rounded-md px-1 text-label text-ink-muted underline">
          No soy {yo.nombre}
        </button>
      </div>
    </Hoja>
  );
}

function Lineas({ items, tachado = false }: { items: ItemMesa[]; tachado?: boolean }) {
  return (
    <ul className={`flex flex-col gap-1 text-small ${tachado ? "text-ink-muted line-through" : ""}`}>
      {items.map((i) => (
        <li key={i.id} className="flex justify-between gap-3">
          <span className="flex min-w-0 flex-col">
            <span>
              {i.cantidad} × {i.nombre}
            </span>
            <NotaItem nota={i.nota} />
          </span>
          <span className="shrink-0">{formatearPesos(i.subtotal)}</span>
        </li>
      ))}
    </ul>
  );
}

function Nota({ icono, children }: { icono: "espera" | "cuenta"; children: React.ReactNode }) {
  const Icono = icono === "espera" ? Clock : ReceiptText;
  return (
    <p className="flex items-start gap-3 text-body text-ink">
      <Icono size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0 text-ink-muted" />
      {children}
    </p>
  );
}
