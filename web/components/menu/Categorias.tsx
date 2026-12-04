"use client";

import { useEffect, useId, useRef, useState } from "react";
import type { MenuComensal } from "@/lib/pedidos";
import { seccionActiva } from "@/lib/seccion-activa";

/**
 * Las categorías del menú: chips fijos arriba y una sección por categoría (docs/diseno, "Categorías").
 * El chip seleccionado sigue a la sección que se lee al desplazar la página. Lo usan el menú del
 * cliente y "Pedir para…" del mesero: los dos se desplazan con la página, no dentro de una caja.
 */
export function Categorias({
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
