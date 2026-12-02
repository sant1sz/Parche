import { defineConfig, globalIgnores } from "eslint/config";
import nextVitals from "eslint-config-next/core-web-vitals";
import nextTs from "eslint-config-next/typescript";

// Solo tokens de diseño (docs/diseno): ningún .tsx escribe colores, fuentes ni radios a mano.
// Las clases de Tailwind de los tokens (bg-ground, text-small, rounded-lg...) y var(--token) sí valen.

// Color fijo: #RGB, #RGBA, #RRGGBB, #RRGGBBAA o funciones de color de CSS.
const COLOR_FIJO =
  String.raw`/#(?:[0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})(?![0-9a-zA-Z_-])|\b(?:rgba?|hsla?|hwb|lab|lch|oklab|oklch|color-mix|color)\(/`;

// Valor arbitrario de Tailwind para color, fuente o radio: bg-[#fff], text-[13px], font-[Inter],
// rounded-[10px], border-[...], [color:...], etc.
const ARBITRARIO =
  String.raw`/(?:^|[\s:!])(?:bg|text|font|leading|tracking|rounded(?:-[a-z]{1,2})?|border(?:-[a-z]{1,2})?|outline|ring|ring-offset|fill|stroke|decoration|divide|placeholder|caret|accent|from|via|to|shadow)-\[|\[(?:color|background(?:-color)?|font(?:-family|-size)?|border-radius):/`;

// Propiedades de style={{ }} que solo pueden recibir var(--token).
const PROPIEDAD_VISUAL =
  String.raw`/^(?:color|background|backgroundColor|borderColor|border\w*Color|outlineColor|fill|stroke|fontFamily|fontSize|borderRadius|border\w*Radius|boxShadow)$/`;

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
      { selector: `Literal[value=${COLOR_FIJO}]`, message: MENSAJE_COLOR },
      { selector: `TemplateElement[value.raw=${COLOR_FIJO}]`, message: MENSAJE_COLOR },
      { selector: `JSXText[value=${COLOR_FIJO}]`, message: MENSAJE_COLOR },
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
