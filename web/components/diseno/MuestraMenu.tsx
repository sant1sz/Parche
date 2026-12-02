import { Plus } from "lucide-react";
import { Logotipo } from "@/components/Logotipo";
import { formatearPesos } from "@/lib/formato";

// Maqueta estática del menú del cliente para la página /diseno. Usa los patrones de
// docs/diseno/sistema-de-diseno.md con datos simulados de Café La Ceiba. No es la pantalla real:
// sus botones están deshabilitados. La fila de categorías sí se desplaza con el dedo, la rueda o
// el teclado (recibe foco y se mueve con las flechas).

type Comensal = { nombre: string; inicial: string; relleno: string };

const TU: Comensal = { nombre: "Tú", inicial: "Tú", relleno: "bg-accent" };
const MATEO: Comensal = { nombre: "Mateo", inicial: "M", relleno: "bg-comensal-2" };
const VALENTINA: Comensal = { nombre: "Valentina", inicial: "V", relleno: "bg-comensal-3" };
const COMENSALES = [TU, MATEO, VALENTINA];

const CATEGORIAS = ["Desayunos", "Almuerzos", "Bebidas calientes", "Bebidas frías", "Postres"];

type Producto = {
  nombre: string;
  precio: number;
  /** Tu cantidad en el carrito. */
  mio?: number;
  /** Lo que eligieron los demás. */
  otros?: { por: Comensal; cantidad: number }[];
  agotado?: boolean;
};

const PRODUCTOS: Producto[] = [
  { nombre: "Calentado paisa", precio: 18000, mio: 1 },
  { nombre: "Huevos pericos con arepa", precio: 12000, otros: [{ por: MATEO, cantidad: 1 }] },
  { nombre: "Arepa de chócolo con quesito", precio: 11000 },
  { nombre: "Desayuno La Ceiba", precio: 19000, otros: [{ por: VALENTINA, cantidad: 1 }, { por: MATEO, cantidad: 1 }] },
  { nombre: "Tamal antioqueño", precio: 16000, agotado: true },
];

const pedidoEnLaMesa = 31000;
const miCarrito = PRODUCTOS.reduce((suma, p) => suma + (p.mio ?? 0) * p.precio, 0);

export function MuestraMenu() {
  return (
    <div className="mx-auto flex w-full max-w-[390px] flex-col gap-6 bg-ground px-5 py-6 text-ink">
      <header className="flex items-start justify-between gap-3">
        <Logotipo />
        <div className="flex flex-col items-end gap-1 text-right text-small text-ink-muted">
          <span>Café La Ceiba, mesa 4</span>
          <span>Demo</span>
        </div>
      </header>

      <section className="flex flex-col gap-4" aria-label="Quién está pidiendo">
        <p className="text-display">¿Qué pide el parche?</p>
        <ul className="flex gap-2">
          {COMENSALES.map((c) => (
            <li
              key={c.nombre}
              title={c.nombre}
              className={`flex size-11 items-center justify-center rounded-pill text-label text-on-accent ${c.relleno}`}
            >
              <span aria-hidden="true">{c.inicial}</span>
              <span className="sr-only">{c.nombre}</span>
            </li>
          ))}
        </ul>
      </section>

      <nav aria-label="Categorías" tabIndex={0} className="sin-barra -mx-5 overflow-x-auto px-5">
        <ul className="flex gap-2">
          {CATEGORIAS.map((nombre, i) => (
            <li key={nombre}>
              <button
                type="button"
                disabled
                aria-pressed={i === 0}
                className={`h-11 whitespace-nowrap rounded-md px-4 text-label ${
                  i === 0 ? "bg-ink text-on-ink" : "bg-surface text-ink"
                }`}
              >
                {nombre}
              </button>
            </li>
          ))}
        </ul>
      </nav>

      <section className="flex flex-col gap-2" aria-label="Desayunos">
        <h3 className="text-title">Desayunos</h3>
        <ul className="flex flex-col">
          {PRODUCTOS.map((p) => (
            <li key={p.nombre} className="flex items-center gap-3 border-b border-line py-4 last:border-b-0">
              <div className="flex min-w-0 flex-1 flex-col gap-1">
                <span className={`text-heading ${p.agotado ? "text-ink-muted" : ""}`}>{p.nombre}</span>
                <span className="text-small text-ink-muted">{p.agotado ? "Agotado" : formatearPesos(p.precio)}</span>
                {p.otros && (
                  <span className="flex flex-wrap gap-2">
                    {p.otros.map((o) => (
                      <span key={o.por.nombre} className="flex items-center gap-1 text-small text-ink-muted">
                        <span
                          className={`flex size-6 items-center justify-center rounded-pill text-small text-on-accent ${o.por.relleno}`}
                          aria-hidden="true"
                        >
                          {o.por.inicial}
                        </span>
                        <span>
                          <span className="sr-only">{o.por.nombre}: </span>
                          {o.cantidad}
                        </span>
                      </span>
                    ))}
                  </span>
                )}
              </div>
              {p.agotado ? null : p.mio ? (
                <span className="flex size-11 shrink-0 items-center justify-center rounded-md bg-accent text-label text-on-accent">
                  <span aria-hidden="true">{p.mio}</span>
                  <span className="sr-only">{p.mio} en tu carrito</span>
                </span>
              ) : (
                <button
                  type="button"
                  disabled
                  aria-label={`Agregar ${p.nombre}`}
                  className="flex size-11 shrink-0 items-center justify-center rounded-md bg-surface text-ink"
                >
                  <Plus size={20} strokeWidth={2} aria-hidden="true" />
                </button>
              )}
            </li>
          ))}
        </ul>
      </section>

      <footer className="flex flex-col gap-3 border-t border-line pt-4">
        <p className="text-small text-ink-muted">Pedido en la mesa: {formatearPesos(pedidoEnLaMesa)}</p>
        <div className="flex gap-3">
          <button type="button" disabled className="h-14 shrink-0 rounded-lg bg-surface px-4 text-label text-ink">
            La mesa
          </button>
          <button
            type="button"
            disabled
            className="flex h-14 flex-1 items-center justify-between rounded-lg bg-accent px-4 text-label text-on-accent"
          >
            <span>Pedir</span>
            <span>{formatearPesos(miCarrito)}</span>
          </button>
        </div>
      </footer>
    </div>
  );
}
