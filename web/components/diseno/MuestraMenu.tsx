import { Bell, Plus } from "lucide-react";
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

const PRODUCTOS: { nombre: string; precio: number; pedido?: { por: Comensal; cantidad: number } }[] = [
  { nombre: "Calentado paisa", precio: 18000, pedido: { por: TU, cantidad: 1 } },
  { nombre: "Huevos pericos con arepa", precio: 12000, pedido: { por: MATEO, cantidad: 1 } },
  { nombre: "Arepa de chócolo con quesito", precio: 11000 },
  { nombre: "Desayuno La Ceiba", precio: 19000, pedido: { por: VALENTINA, cantidad: 1 } },
  { nombre: "Changua", precio: 13000 },
];

const totalMesa = PRODUCTOS.reduce((suma, p) => suma + (p.pedido ? p.precio * p.pedido.cantidad : 0), 0);
const miParte = PRODUCTOS.reduce(
  (suma, p) => suma + (p.pedido?.por === TU ? p.precio * p.pedido.cantidad : 0),
  0,
);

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

      <ul className="flex flex-col">
        {PRODUCTOS.map((p) => (
          <li key={p.nombre} className="flex items-center gap-3 border-b border-line py-4 last:border-b-0">
            <div className="flex min-w-0 flex-1 flex-col gap-1">
              <span className="text-heading">{p.nombre}</span>
              <span className="text-small text-ink-muted">
                {formatearPesos(p.precio)}
                {p.pedido &&
                  (p.pedido.por === TU ? (
                    <span>
                      , lo pediste <span className="text-accent-text">tú</span>
                    </span>
                  ) : (
                    <span>, lo pidió {p.pedido.por.nombre}</span>
                  ))}
              </span>
            </div>
            {p.pedido ? (
              <span
                className={`flex size-11 shrink-0 items-center justify-center rounded-md text-label text-on-accent ${p.pedido.por.relleno}`}
              >
                <span aria-hidden="true">{p.pedido.cantidad}</span>
                <span className="sr-only">
                  {p.pedido.cantidad} en el pedido de {p.pedido.por === TU ? "ti" : p.pedido.por.nombre}
                </span>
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

      <footer className="flex flex-col gap-3">
        <p className="text-small text-ink-muted">Total de la mesa: {formatearPesos(totalMesa)}</p>
        <div className="flex gap-3">
          <button
            type="button"
            disabled
            aria-label="Llamar al mesero"
            className="flex size-14 shrink-0 items-center justify-center rounded-lg bg-surface text-ink"
          >
            <Bell size={22} strokeWidth={2} aria-hidden="true" />
          </button>
          <button
            type="button"
            disabled
            className="flex h-14 flex-1 items-center justify-between rounded-lg bg-accent px-4 text-label text-on-accent"
          >
            <span>Enviar mi parte</span>
            <span>{formatearPesos(miParte)}</span>
          </button>
        </div>
      </footer>
    </div>
  );
}
