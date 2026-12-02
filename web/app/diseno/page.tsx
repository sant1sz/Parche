import { CircleAlert } from "lucide-react";
import type { Metadata } from "next";
import { Logotipo } from "@/components/Logotipo";
import { MuestraMenu } from "@/components/diseno/MuestraMenu";
import { contraste, formatearContraste } from "@/lib/contraste";
import { colores, espacios, estilosDeTexto, radios, temas, type Tema } from "@/lib/tokens";

export const metadata: Metadata = {
  title: "Sistema de diseño",
  description: "Colores, tipografía, espacios y radios de Parche en los temas Noche y Día.",
  robots: { index: false },
};

const DESCRIPCION_TEMA: Record<Tema, string> = {
  noche: "Por defecto, para el menú del cliente y la pantalla de cocina.",
  dia: "Para locales con luz natural o terraza, donde una pantalla oscura se lee mal.",
};

// Contra qué fondo se mide cada color: el texto sobre su fondo real; el resto, contra ground.
const FONDO_DE: Record<string, string> = { "on-ink": "ink", "on-accent": "accent" };

const EJEMPLO_DE_TEXTO: Record<string, string> = {
  display: "¿Qué pide el parche?",
  title: "Café La Ceiba",
  heading: "Calentado paisa",
  body: "Frijoles y arroz calentados, huevo frito, chorizo, arepa y quesito.",
  label: "Enviar mi parte",
  small: "$18.000, lo pidió Mateo",
};

const CLASE_DE_TEXTO: Record<string, string> = {
  display: "text-display",
  title: "text-title",
  heading: "text-heading",
  body: "text-body",
  label: "text-label",
  small: "text-small",
};

const CLASE_DE_RADIO: Record<string, string> = {
  "radius-md": "rounded-md",
  "radius-lg": "rounded-lg",
  "radius-pill": "rounded-pill",
};

const valor = (nombre: string, tema: Tema) => colores.find((c) => c.name === nombre)!.value[tema];

export default function PaginaDiseno() {
  return (
    <main className="mx-auto flex w-full max-w-6xl flex-col gap-12 px-5 py-10">
      <header className="flex max-w-2xl flex-col gap-4">
        <Logotipo tamano="display" />
        <h1 className="text-title">Sistema de diseño</h1>
        <p className="text-body text-ink-muted">
          Colores, tipografía, espacios y radios de Parche en sus dos temas. Los valores salen de{" "}
          <code className="font-sans text-ink">docs/diseno/tokens.json</code> y las reglas, de{" "}
          <code className="font-sans text-ink">docs/diseno/sistema-de-diseno.md</code>. Los datos del menú son de demostración.
        </p>
      </header>

      <section aria-labelledby="temas" className="flex min-w-0 flex-col gap-6">
        <h2 id="temas" className="text-title">
          El menú en los dos temas
        </h2>
        <div className="grid gap-6 md:grid-cols-2">
          {temas.map((tema) => (
            <figure key={tema.id} data-theme={tema.id} className="flex min-w-0 flex-col overflow-hidden rounded-lg border border-line bg-ground text-ink">
              <figcaption className="flex flex-col gap-1 border-b border-line px-5 py-4">
                <span className="text-heading">{tema.name}</span>
                <span className="text-small text-ink-muted">{DESCRIPCION_TEMA[tema.id]}</span>
                <span className="text-small text-ink-muted">Maqueta de muestra: los botones están deshabilitados.</span>
              </figcaption>
              <MuestraMenu />
            </figure>
          ))}
        </div>
      </section>

      <section aria-labelledby="colores" className="flex min-w-0 flex-col gap-6">
        <div className="flex max-w-2xl flex-col gap-2">
          <h2 id="colores" className="text-title">
            Colores
          </h2>
          <p className="text-body text-ink-muted">
            El contraste se mide contra ground, salvo on-ink (contra ink) y on-accent (contra accent). El texto
            necesita al menos 4,5:1.
          </p>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full min-w-[44rem] border-collapse text-left">
            <thead className="text-label text-ink-muted">
              <tr className="border-b border-line">
                <th scope="col" className="py-3 pr-4">Token</th>
                {temas.map((t) => (
                  <th key={t.id} scope="col" className="py-3 pr-4">{t.name}</th>
                ))}
                <th scope="col" className="py-3">Uso</th>
              </tr>
            </thead>
            <tbody>
              {colores.map((c) => {
                const fondo = FONDO_DE[c.name] ?? "ground";
                return (
                  <tr key={c.name} className="border-b border-line align-top">
                    <th scope="row" className="py-4 pr-4 text-heading">{c.name}</th>
                    {temas.map((t) => (
                      <td key={t.id} className="py-4 pr-4">
                        <div className="flex items-center gap-3">
                          <span
                            data-theme={t.id}
                            className="flex size-11 shrink-0 items-center justify-center rounded-md border border-line bg-ground"
                          >
                            <span className="size-7 rounded-md" style={{ backgroundColor: `var(--${c.name})` }} />
                          </span>
                          <span className="flex flex-col text-small">
                            <span className="text-ink">{c.value[t.id]}</span>
                            <span className="text-ink-muted">
                              {c.name === fondo
                                ? "Fondo"
                                : `${formatearContraste(contraste(c.value[t.id], valor(fondo, t.id)))} sobre ${fondo}`}
                            </span>
                          </span>
                        </div>
                      </td>
                    ))}
                    <td className="max-w-md py-4 text-small text-ink-muted">{c.usage}</td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </section>

      <section aria-labelledby="errores" className="flex min-w-0 flex-col gap-6">
        <div className="flex max-w-2xl flex-col gap-2">
          <h2 id="errores" className="text-title">
            Errores
          </h2>
          <p className="text-body text-ink-muted">
            danger es solo para errores: texto o ícono sobre el fondo, siempre con un ícono y un mensaje que diga qué
            pasó y qué hacer. Nunca como relleno de botones ni para avisos que no son errores.
          </p>
        </div>
        <div className="grid gap-6 md:grid-cols-2">
          {temas.map((tema) => (
            <div
              key={tema.id}
              data-theme={tema.id}
              className="flex min-w-0 flex-col gap-4 rounded-lg border border-line bg-ground p-5 text-ink"
            >
              <span className="text-small text-ink-muted">{tema.name}</span>
              <div className="flex flex-col gap-2">
                <span className="text-label">Correo</span>
                <span className="flex h-12 items-center rounded-md border border-line bg-surface px-4 text-body text-ink-muted">
                  mesero@cafelaceiba
                </span>
                <p className="flex items-center gap-2 text-small text-danger">
                  <CircleAlert size={18} strokeWidth={2} aria-hidden="true" className="shrink-0" />
                  Escribe un correo válido.
                </p>
              </div>
              <p className="flex items-start gap-3 text-body text-danger">
                <CircleAlert size={20} strokeWidth={2} aria-hidden="true" className="mt-0.5 shrink-0" />
                La cocina no pudo recibir tu pedido. Revisa tu conexión y vuelve a enviarlo.
              </p>
            </div>
          ))}
        </div>
      </section>

      <section aria-labelledby="acciones-personal" className="flex min-w-0 flex-col gap-6">
        <div className="flex max-w-2xl flex-col gap-2">
          <h2 id="acciones-personal" className="text-title">
            Acciones en listas del personal
          </h2>
          <p className="text-body text-ink-muted">
            Cuando hay varios elementos en la misma pantalla, la acción principal de cada uno usa ink con on-ink. Las
            secundarias o destructivas van en surface y piden una segunda confirmación en el mismo lugar. accent queda
            para la única acción principal de la pantalla.
          </p>
        </div>
        <div className="grid gap-6 md:grid-cols-2">
          {temas.map((tema) => (
            <div
              key={tema.id}
              data-theme={tema.id}
              className="flex min-w-0 flex-col gap-4 rounded-lg border border-line bg-ground p-5 text-ink"
            >
              <div className="flex items-baseline justify-between gap-3">
                <span className="text-title">Mesa 4</span>
                <span className="text-label">Por confirmar: 2</span>
              </div>
              <span className="text-small text-ink-muted">{tema.name}</span>
              <span className="flex h-12 items-center justify-center rounded-lg bg-ink px-4 text-label text-on-ink">
                Confirmar a los 2
              </span>
              <span className="flex h-12 items-center justify-center rounded-lg bg-surface px-4 text-label">
                Cerrar mesa
              </span>
              <div className="flex flex-col gap-2">
                <p className="text-body">¿Cerrar la mesa 4? Sus comensales ya no podrán pedir.</p>
                <div className="flex gap-2">
                  <span className="flex h-12 flex-1 items-center justify-center rounded-lg bg-surface px-4 text-label">
                    Sí, cerrar
                  </span>
                  <span className="flex h-12 flex-1 items-center justify-center rounded-lg px-4 text-label text-ink-muted">
                    Cancelar
                  </span>
                </div>
              </div>
            </div>
          ))}
        </div>
      </section>

      <section aria-labelledby="tipografia" className="flex min-w-0 flex-col gap-6">
        <div className="flex max-w-2xl flex-col gap-2">
          <h2 id="tipografia" className="text-title">
            Tipografía
          </h2>
          <p className="text-body text-ink-muted">
            Bricolage Grotesque para el logotipo y los títulos; Inter para todo lo demás.
          </p>
        </div>
        <ul className="flex flex-col">
          {estilosDeTexto.map((e) => (
            <li key={e.name} className="grid gap-2 border-b border-line py-5 md:grid-cols-[12rem_1fr] md:gap-6">
              <div className="flex flex-col gap-1 text-small">
                <span className="text-label text-ink">text-{e.name}</span>
                <span className="text-ink-muted">
                  {e.family === "display" ? "Bricolage Grotesque" : "Inter"} {e.fontWeight}, {e.fontSize} sobre{" "}
                  {e.lineHeight}
                </span>
              </div>
              <p className={CLASE_DE_TEXTO[e.name]}>{EJEMPLO_DE_TEXTO[e.name]}</p>
            </li>
          ))}
        </ul>
      </section>

      <div className="grid gap-12 md:grid-cols-2">
        <section aria-labelledby="espacios" className="flex min-w-0 flex-col gap-6">
          <h2 id="espacios" className="text-title">
            Espacios
          </h2>
          <ul className="flex flex-col gap-4">
            {espacios.map((s) => (
              <li key={s.name} className="flex flex-col gap-2">
                <div className="flex items-center gap-3">
                  <span className="h-4 bg-accent" style={{ width: `var(--${s.name})` }} />
                  <span className="text-label">
                    {s.name} <span className="text-small text-ink-muted">{s.value}</span>
                  </span>
                </div>
                <span className="text-small text-ink-muted">{s.usage}</span>
              </li>
            ))}
          </ul>
        </section>

        <section aria-labelledby="radios" className="flex min-w-0 flex-col gap-6">
          <h2 id="radios" className="text-title">
            Radios
          </h2>
          <ul className="flex flex-col gap-4">
            {radios.map((r) => (
              <li key={r.name} className="flex items-center gap-4">
                <span className={`size-14 shrink-0 bg-surface ${CLASE_DE_RADIO[r.name]}`} />
                <span className="flex flex-col gap-1">
                  <span className="text-label">
                    {r.name} <span className="text-small text-ink-muted">{r.value}</span>
                  </span>
                  <span className="text-small text-ink-muted">{r.usage}</span>
                </span>
              </li>
            ))}
          </ul>
        </section>
      </div>
    </main>
  );
}
