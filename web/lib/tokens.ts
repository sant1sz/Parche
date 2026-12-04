// Generado por web/scripts/tokens.mjs desde docs/diseno/tokens.json. No editar a mano.

export const temas = [
  {
    "id": "noche",
    "name": "Noche"
  },
  {
    "id": "dia",
    "name": "Día"
  }
] as const;

export type Tema = (typeof temas)[number]["id"];

export const temaPorDefecto: Tema = "noche";

export const colores = [
  {
    "name": "ground",
    "value": {
      "noche": "#121110",
      "dia": "#FAF7F2"
    },
    "usage": "Fondo de toda la pantalla."
  },
  {
    "name": "surface",
    "value": {
      "noche": "#24211E",
      "dia": "#E6DDD1"
    },
    "usage": "Chips de categoría sin seleccionar, botones secundarios y de ícono (llamar al mesero, agregar)."
  },
  {
    "name": "line",
    "value": {
      "noche": "#2A2622",
      "dia": "#E2DAD0"
    },
    "usage": "Divisores entre productos y bordes finos. Nunca para texto."
  },
  {
    "name": "ink",
    "value": {
      "noche": "#F5F1EA",
      "dia": "#1A1715"
    },
    "usage": "Texto principal sobre ground y surface. También el fondo del chip de categoría seleccionado."
  },
  {
    "name": "ink-muted",
    "value": {
      "noche": "#B5ADA3",
      "dia": "#5E564E"
    },
    "usage": "Texto secundario sobre ground: precios en lista, descripciones, totales de la mesa. Pasa 4.5:1 en ambos temas."
  },
  {
    "name": "on-ink",
    "value": {
      "noche": "#121110",
      "dia": "#FAF7F2"
    },
    "usage": "Texto sobre un fondo ink (chip de categoría seleccionado)."
  },
  {
    "name": "accent",
    "value": {
      "noche": "#FF7A4D",
      "dia": "#FF7A4D"
    },
    "usage": "Relleno de la acción principal (Pedir en el menú, Pagar mi parte en la cuenta), cantidades propias en el carrito y avatar de 'Tú'. Siempre con texto on-accent encima."
  },
  {
    "name": "on-accent",
    "value": {
      "noche": "#121110",
      "dia": "#121110"
    },
    "usage": "Texto e íconos sobre accent (7:1)."
  },
  {
    "name": "accent-text",
    "value": {
      "noche": "#FF7A4D",
      "dia": "#B8431A"
    },
    "usage": "Accent usado como texto o ícono sobre ground: el logotipo 'parche' y la palabra 'tú'. En Día es más oscuro para pasar 4.5:1."
  },
  {
    "name": "comensal-2",
    "value": {
      "noche": "#7FD1B9",
      "dia": "#7FD1B9"
    },
    "usage": "Relleno del avatar y de las cantidades del segundo comensal de la mesa. Solo como relleno con texto on-accent; como texto solo en Noche."
  },
  {
    "name": "comensal-3",
    "value": {
      "noche": "#C9B6F2",
      "dia": "#C9B6F2"
    },
    "usage": "Relleno del avatar y de las cantidades del tercer comensal. Solo como relleno con texto on-accent; como texto solo en Noche."
  },
  {
    "name": "danger",
    "value": {
      "noche": "#FF8A8A",
      "dia": "#B42318"
    },
    "usage": "Texto e íconos de error sobre ground (mensajes de formulario, pedido rechazado). Siempre con un ícono y un texto que explique el error: nunca el color solo. También, sin relleno, la opción peligrosa de una confirmación que no se deshace (\"Cerrar de todos modos\"). Pasa 4.5:1 en ambos temas."
  },
  {
    "name": "estado-nuevo",
    "value": {
      "noche": "#FFD23F",
      "dia": "#FFD23F"
    },
    "usage": "Cocina: franja del pedido nuevo (todavía nadie lo empezó). Mesero: franja del llamado que espera hace 2 minutos o más (\"Esperando 3 min\"). Siempre con el estado escrito encima en on-accent (13,1:1). Más amarillo y el doble de claro que accent, para no confundirlos a 2–3 m. En Día lleva un borde ink de 2 px, porque contra el fondo claro queda en 1,35:1."
  },
  {
    "name": "estado-listo",
    "value": {
      "noche": "#5BD68A",
      "dia": "#1F9E55"
    },
    "usage": "Cocina: franja del pedido listo para llevar. Siempre con el estado escrito encima en on-accent (10,3:1 en Noche, 5,5:1 en Día)."
  },
  {
    "name": "qr-claro",
    "value": {
      "noche": "#FFFFFF",
      "dia": "#FFFFFF"
    },
    "usage": "Solo para códigos QR que genera Parche (el Wi-Fi): el fondo del código y su margen. Igual en los dos temas: una cámara lee mejor oscuro sobre blanco."
  },
  {
    "name": "qr-oscuro",
    "value": {
      "noche": "#000000",
      "dia": "#000000"
    },
    "usage": "Solo para los módulos de los códigos QR que genera Parche, sobre qr-claro (21:1). Nunca para texto ni para fondos."
  }
] as const;

export const familias = {
  "display": "\"Bricolage Grotesque\", system-ui, sans-serif",
  "sans": "Inter, system-ui, sans-serif"
} as const;

export const estilosDeTexto = [
  {
    "name": "display",
    "fontSize": "40px",
    "lineHeight": "40px",
    "fontWeight": 800,
    "letterSpacing": "-1.2px",
    "family": "display"
  },
  {
    "name": "title",
    "fontSize": "24px",
    "lineHeight": "28px",
    "fontWeight": 800,
    "letterSpacing": "-0.8px",
    "family": "display"
  },
  {
    "name": "heading",
    "fontSize": "16px",
    "lineHeight": "22px",
    "fontWeight": 600,
    "family": "sans"
  },
  {
    "name": "body",
    "fontSize": "15px",
    "lineHeight": "22px",
    "fontWeight": 400,
    "family": "sans"
  },
  {
    "name": "label",
    "fontSize": "14px",
    "lineHeight": "18px",
    "fontWeight": 600,
    "family": "sans"
  },
  {
    "name": "small",
    "fontSize": "13px",
    "lineHeight": "18px",
    "fontWeight": 400,
    "family": "sans"
  },
  {
    "name": "cocina-mesa",
    "fontSize": "56px",
    "lineHeight": "56px",
    "fontWeight": 800,
    "letterSpacing": "-1.6px",
    "family": "display"
  },
  {
    "name": "cocina-linea",
    "fontSize": "28px",
    "lineHeight": "34px",
    "fontWeight": 600,
    "family": "sans"
  },
  {
    "name": "cocina-nota",
    "fontSize": "22px",
    "lineHeight": "28px",
    "fontWeight": 400,
    "family": "sans"
  },
  {
    "name": "cocina-etiqueta",
    "fontSize": "20px",
    "lineHeight": "24px",
    "fontWeight": 700,
    "family": "sans"
  }
] as const;

export const espacios = [
  {
    "name": "space-1",
    "value": "4px",
    "usage": "Separación entre un nombre y su detalle."
  },
  {
    "name": "space-2",
    "value": "8px",
    "usage": "Entre chips de categoría."
  },
  {
    "name": "space-3",
    "value": "12px",
    "usage": "Entre elementos de una fila de producto; entre botones del pie."
  },
  {
    "name": "space-4",
    "value": "16px",
    "usage": "Relleno vertical de cada fila de producto y de los botones grandes."
  },
  {
    "name": "space-5",
    "value": "20px",
    "usage": "Margen lateral de la pantalla en el celular."
  },
  {
    "name": "space-6",
    "value": "24px",
    "usage": "Separación entre secciones (encabezado, categorías, lista, pie)."
  }
] as const;

export const radios = [
  {
    "name": "radius-md",
    "value": "12px",
    "usage": "Chips de categoría, botones de agregar y cantidades."
  },
  {
    "name": "radius-lg",
    "value": "16px",
    "usage": "Botones grandes del pie: acción principal y llamar al mesero."
  },
  {
    "name": "radius-pill",
    "value": "999px",
    "usage": "Avatares de los comensales y etiquetas pequeñas."
  }
] as const;
