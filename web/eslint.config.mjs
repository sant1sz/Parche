import { defineConfig, globalIgnores } from "eslint/config";
import nextVitals from "eslint-config-next/core-web-vitals";
import nextTs from "eslint-config-next/typescript";

// Solo tokens de diseño (docs/diseno): ningún .tsx escribe colores, fuentes ni radios a mano.
// Las clases de Tailwind de los tokens (bg-ground, text-small, rounded-lg...) y var(--token) sí valen.

// Color fijo: #RGB, #RGBA, #RRGGBB, #RRGGBBAA o funciones de color de CSS.
const COLOR_FIJO =
  String.raw`/#(?:[0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})(?![0-9a-zA-Z_-])|\b(?:rgba?|hsla?|hwb|lab|lch|oklab|oklch|color-mix)\(/`;

// Colores con nombre de CSS. Solo se buscan dentro de style={{ }}: en textos visibles "rojo" o
// "naranja" son palabras, no colores.
const COLOR_CON_NOMBRE =
  String.raw`/\b(?:black|white|red|green|blue|yellow|orange|purple|pink|gray|grey|brown|cyan|magenta|navy|teal|maroon|olive|lime|silver|gold|beige|coral|salmon|crimson|indigo|violet|tomato|tan|ivory|khaki)\b/i`;

// Atributos que llevan identificadores o rutas, no estilos: "#cafe" ahí es un ancla.
const ATRIBUTO_NO_VISUAL = String.raw`/^(?:href|id|htmlFor|src|action|key|name|aria-[a-z]+)$/`;

// Valor arbitrario de Tailwind para color, fuente o radio: bg-[#fff], text-[13px], font-[Inter],
// rounded-[10px], border-[...], [color:...], etc.
const ARBITRARIO =
  String.raw`/(?:^|[\s:!])(?:bg|text|font|leading|tracking|rounded(?:-[a-z]{1,2})?|border(?:-[a-z]{1,2})?|outline|ring|ring-offset|fill|stroke|decoration|divide|placeholder|caret|accent|from|via|to|shadow)-\[|\[(?:color|background(?:-color)?|font(?:-family|-size)?|border-radius):/`;

// Propiedades de style={{ }} que solo pueden recibir var(--token): cualquier *Color, los atajos
// que pueden llevar un color (border, outline, background, font, textDecoration...) y los radios.
const PROPIEDAD_VISUAL =
  String.raw`/^(?:\w*Color|color|background|backgroundImage|border|border(?:Top|Right|Bottom|Left|Block|Inline)\w*|outline|columnRule|textDecoration|textEmphasis|fill|stroke|font|fontFamily|fontSize|\w*Radius|boxShadow|textShadow)$/`;

const MENSAJE_COLOR =
  "Color fijo: usa un token de docs/diseno (clase como bg-ground o text-ink, o var(--token)).";
const MENSAJE_ARBITRARIO =
  "Valor arbitrario de color, fuente o radio en Tailwind: usa la clase del token (bg-surface, text-small, rounded-md...).";
const MENSAJE_STYLE =
  "En style, los colores, fuentes y radios solo pueden ser var(--token) de docs/diseno.";

const soloTokens = {
  files: ["**/*.tsx"],
  rules: {
    "no-restricted-syntax": [
      "error",
      {
        selector: `Literal[value=${COLOR_FIJO}]:not(JSXAttribute[name.name=${ATRIBUTO_NO_VISUAL}] > Literal)`,
        message: MENSAJE_COLOR,
      },
      { selector: `TemplateElement[value.raw=${COLOR_FIJO}]`, message: MENSAJE_COLOR },
      {
        selector: `JSXAttribute[name.name="style"] Literal[value=${COLOR_CON_NOMBRE}]`,
        message: MENSAJE_COLOR,
      },
      {
        selector: `JSXAttribute[name.name="style"] TemplateElement[value.raw=${COLOR_CON_NOMBRE}]`,
        message: MENSAJE_COLOR,
      },
      { selector: `Literal[value=${ARBITRARIO}]`, message: MENSAJE_ARBITRARIO },
      { selector: `TemplateElement[value.raw=${ARBITRARIO}]`, message: MENSAJE_ARBITRARIO },
      {
        selector: `Property[key.name=${PROPIEDAD_VISUAL}] > Literal.value:not([value=/^var\\(--[a-z0-9-]+\\)$/])`,
        message: MENSAJE_STYLE,
      },
      {
        selector: `Property[key.name=${PROPIEDAD_VISUAL}] > TemplateLiteral.value:not(:has(TemplateElement[value.raw=/^var\\(--/]))`,
        message: MENSAJE_STYLE,
      },
    ],
  },
};

const eslintConfig = defineConfig([
  ...nextVitals,
  ...nextTs,
  soloTokens,
  // Reemplaza los ignorados por defecto de eslint-config-next.
  globalIgnores([
    // Los mismos que trae eslint-config-next por defecto:
    ".next/**",
    "out/**",
    "build/**",
    "next-env.d.ts",
  ]),
]);

export default eslintConfig;
