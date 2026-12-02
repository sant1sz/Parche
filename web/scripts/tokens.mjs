// Genera los tokens de diseño de la web a partir de docs/diseno/tokens.json, que es la fuente
// de verdad visual de Parche. Escribe:
//   - app/tokens.css: variables CSS por tema (data-theme="noche" | "dia") y el @theme de Tailwind.
//   - lib/tokens.ts:  los mismos datos tipados, para la página /diseno.
//
// Uso:
//   node scripts/tokens.mjs           genera los archivos
//   node scripts/tokens.mjs --check   falla si los archivos no coinciden con tokens.json (CI)

import { readFileSync, writeFileSync, existsSync } from "node:fs";
import { dirname, resolve, relative } from "node:path";
import { fileURLToPath } from "node:url";

const web = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const origen = resolve(web, "../docs/diseno/tokens.json");
const destinoCss = resolve(web, "app/tokens.css");
const destinoTs = resolve(web, "lib/tokens.ts");

const verificar = process.argv.includes("--check");

// Si solo se recibe la carpeta web/ (por ejemplo, un build de Docker con contexto web/), no hay
// tokens.json, pero los archivos generados ya están en el repositorio: se usan tal cual.
if (!existsSync(origen)) {
  if (!verificar && existsSync(destinoCss) && existsSync(destinoTs)) {
    console.warn("tokens: no se encontró docs/diseno/tokens.json; se usan los archivos generados que ya existen.");
    process.exit(0);
  }
  fallar(`No se encontró ${relative(web, origen)}.`);
}

const tokens = JSON.parse(readFileSync(origen, "utf8"));
const TEMA_POR_DEFECTO = "noche";
const ESQUEMA = { noche: "dark", dia: "light" };
const AVISO = "Generado por web/scripts/tokens.mjs desde docs/diseno/tokens.json. No editar a mano.";

// ---------------------------------------------------------------------------------------------
// Validación: si tokens.json cambia de forma, mejor fallar aquí que generar CSS a medias.

const temas = tokens.color.themes.map((t) => t.id);
if (!temas.includes(TEMA_POR_DEFECTO)) fallar(`Falta el tema por defecto "${TEMA_POR_DEFECTO}".`);
for (const t of tokens.color.tokens) {
  for (const tema of temas) {
    if (!/^#[0-9a-fA-F]{6}$/.test(t.value[tema] ?? "")) {
      fallar(`El color "${t.name}" no tiene un valor hexadecimal válido para el tema "${tema}".`);
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Conversión de unidades. Los tamaños de letra pasan a rem para respetar el tamaño de letra que
// la persona configuró en su teléfono; el espaciado entre letras, a em del propio tamaño.

const px = (valor) => {
  const n = Number(String(valor).replace(/px$/, ""));
  if (Number.isNaN(n)) fallar(`Valor en px inválido: ${valor}`);
  return n;
};
const rem = (valor) => `${redondear(px(valor) / 16)}rem`;
const em = (valor, tamano) => `${redondear(px(valor) / px(tamano))}em`;
const redondear = (n) => Number(n.toFixed(4));

// ---------------------------------------------------------------------------------------------
// CSS

const estilos = tokens.type.groups.flatMap((g) => g.styles.map((s) => ({ ...s, family: g.family })));

const bloqueTema = (tema) =>
  tokens.color.tokens.map((t) => `  --${t.name}: ${t.value[tema].toUpperCase()};`).join("\n");

const css = `/* ${AVISO} */

/* Colores por tema. "noche" es el tema por defecto. */
:root,
[data-theme="${TEMA_POR_DEFECTO}"] {
  color-scheme: ${ESQUEMA[TEMA_POR_DEFECTO] ?? "normal"};
${bloqueTema(TEMA_POR_DEFECTO)}
}
${temas
  .filter((t) => t !== TEMA_POR_DEFECTO)
  .map(
    (tema) => `
[data-theme="${tema}"] {
  color-scheme: ${ESQUEMA[tema] ?? "normal"};
${bloqueTema(tema)}
}`,
  )
  .join("\n")}

/* Espaciado y familias, iguales en todos los temas. Los radios los publica Tailwind (@theme). */
:root {
${tokens.spacing.tokens.map((t) => `  --${t.name}: ${t.value};`).join("\n")}
${Object.entries(tokens.type.families)
  .map(([nombre, valor]) => `  --familia-${nombre}: ${valor};`)
  .join("\n")}
}

/*
 * Tailwind solo conoce los tokens: se borra la paleta, las fuentes, los radios, los tamaños de
 * texto y las sombras que trae por defecto (el sistema no usa sombras). Así "bg-red-500" o
 * "rounded-xl" no compilan.
 */
@theme {
  --color-*: initial;
  --font-*: initial;
  --radius-*: initial;
  --text-*: initial;
  --shadow-*: initial;
  --inset-shadow-*: initial;
  --drop-shadow-*: initial;
  --text-shadow-*: initial;

  /* Radios: mismo nombre de variable que el token (--radius-md) y clase rounded-md. */
${tokens.radius.tokens.map((t) => `  --${t.name}: ${t.value};`).join("\n")}
}

@theme inline {
${tokens.color.tokens.map((t) => `  --color-${t.name}: var(--${t.name});`).join("\n")}

  /* next/font define --fuente-bricolage y --fuente-inter en <html>; si faltan, se usa la familia de tokens.json. */
  --font-display: var(--fuente-bricolage, ${tokens.type.families.display});
  --font-sans: var(--fuente-inter, ${tokens.type.families.sans});

${estilos
  .map((s) =>
    [
      `  --text-${s.name}: ${rem(s.fontSize)};`,
      `  --text-${s.name}--line-height: ${rem(s.lineHeight)};`,
      `  --text-${s.name}--font-weight: ${s.fontWeight};`,
      s.letterSpacing ? `  --text-${s.name}--letter-spacing: ${em(s.letterSpacing, s.fontSize)};` : null,
    ]
      .filter(Boolean)
      .join("\n"),
  )
  .join("\n")}
}

/* Los estilos de la familia display (logotipo y títulos) usan Bricolage Grotesque sin tener que
   repetir font-display en cada uso. */
@layer utilities {
${estilos
  .filter((s) => s.family === "display")
  .map((s) => `  .text-${s.name} {\n    font-family: var(--font-display);\n  }`)
  .join("\n")}
}
`;

// ---------------------------------------------------------------------------------------------
// TypeScript

const ts = `// ${AVISO}

export const temas = ${JSON.stringify(tokens.color.themes, null, 2)} as const;

export type Tema = (typeof temas)[number]["id"];

export const temaPorDefecto: Tema = "${TEMA_POR_DEFECTO}";

export const colores = ${JSON.stringify(tokens.color.tokens, null, 2)} as const;

export const familias = ${JSON.stringify(tokens.type.families, null, 2)} as const;

export const estilosDeTexto = ${JSON.stringify(estilos, null, 2)} as const;

export const espacios = ${JSON.stringify(tokens.spacing.tokens, null, 2)} as const;

export const radios = ${JSON.stringify(tokens.radius.tokens, null, 2)} as const;
`;

// ---------------------------------------------------------------------------------------------

const archivos = [
  [destinoCss, css],
  [destinoTs, ts],
];

if (verificar) {
  const desactualizados = archivos.filter(
    ([ruta, contenido]) => !existsSync(ruta) || readFileSync(ruta, "utf8") !== contenido,
  );
  if (desactualizados.length > 0) {
    fallar(
      `Estos archivos no coinciden con docs/diseno/tokens.json: ${desactualizados
        .map(([ruta]) => relative(web, ruta))
        .join(", ")}. Corre "npm run tokens" y haz commit del resultado.`,
    );
  }
  console.log("Tokens al día.");
} else {
  for (const [ruta, contenido] of archivos) writeFileSync(ruta, contenido);
  console.log(`Tokens generados: ${archivos.map(([ruta]) => relative(web, ruta)).join(", ")}`);
}

function fallar(mensaje) {
  console.error(`tokens: ${mensaje}`);
  process.exit(1);
}
