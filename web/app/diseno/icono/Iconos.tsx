"use client";

import { useEffect, useRef } from "react";

/** Qué parte del alto del ícono ocupa la letra (lo que se ve: del tope del ojo al final del trazo). */
const ALTO_DE_LA_LETRA = 0.62;
/**
 * Maskable: Android recorta todo lo que queda fuera del círculo central del 80 % (radio 0,4). La letra se
 * achica si hace falta para que las esquinas de su caja queden dentro, con un poco de aire (radio 0,38).
 */
const RADIO_SEGURO = 0.38;

const ICONOS = [
  { id: "icono-512", lado: 512, maskable: false },
  { id: "icono-192", lado: 192, maskable: false },
  { id: "apple-touch-icon", lado: 180, maskable: false },
  { id: "icono-maskable-512", lado: 512, maskable: true },
] as const;

/**
 * Dibuja cada ícono en un canvas: la "p" del logotipo en Bricolage 800 y `accent-text` sobre `ground`.
 * El tamaño y la posición salen de la tinta de la letra (measureText), no de su caja de línea: así ocupa
 * justo ALTO_DE_LA_LETRA del alto y queda centrada; el ojo cae un poco arriba del centro y el trazo baja.
 */
export function Iconos() {
  const muestra = useRef<HTMLSpanElement>(null);
  const lienzos = useRef<(HTMLCanvasElement | null)[]>([]);

  useEffect(() => {
    let vigente = true;
    (async () => {
      const estilo = getComputedStyle(muestra.current!);
      const fuente = estilo.fontFamily;
      await document.fonts.load(`800 100px ${fuente}`);
      if (!vigente) return;
      const letra = estilo.color;
      const fondo = getComputedStyle(muestra.current!.parentElement!).backgroundColor;

      ICONOS.forEach(({ lado, maskable }, i) => {
        const lienzo = lienzos.current[i]!;
        const ctx = lienzo.getContext("2d")!;
        ctx.fillStyle = fondo;
        ctx.fillRect(0, 0, lado, lado);

        // Se mide a 1000 px y se escala: la tinta es proporcional al tamaño.
        ctx.font = `800 1000px ${fuente}`;
        const m = ctx.measureText("p");
        const altoTinta = (m.actualBoundingBoxAscent + m.actualBoundingBoxDescent) / 1000;
        const anchoTinta = (m.actualBoundingBoxLeft + m.actualBoundingBoxRight) / 1000;
        let alto = ALTO_DE_LA_LETRA;
        if (maskable) alto = Math.min(alto, (2 * RADIO_SEGURO) / Math.hypot(1, anchoTinta / altoTinta));
        const tamano = (alto * lado) / altoTinta;
        const escala = tamano / 1000;

        ctx.font = `800 ${tamano}px ${fuente}`;
        ctx.fillStyle = letra;
        ctx.textBaseline = "alphabetic";
        ctx.fillText(
          "p",
          lado / 2 + ((m.actualBoundingBoxLeft - m.actualBoundingBoxRight) * escala) / 2,
          lado / 2 + ((m.actualBoundingBoxAscent - m.actualBoundingBoxDescent) * escala) / 2,
        );
        lienzo.dataset.fuente = fuente;
        lienzo.dataset.alto = alto.toFixed(3);
      });
      document.body.dataset.iconosListos = "true";
    })();
    return () => {
      vigente = false;
    };
  }, []);

  return (
    <>
      {/* De aquí se leen la fuente y el color de la letra, tal como los resuelven los tokens. */}
      <span ref={muestra} aria-hidden="true" className="sr-only font-display font-extrabold text-accent-text">
        p
      </span>
      {ICONOS.map(({ id, lado }, i) => (
        <canvas
          key={id}
          id={id}
          data-lado={lado}
          width={lado}
          height={lado}
          ref={(el) => {
            lienzos.current[i] = el;
          }}
          style={{ width: lado, height: lado }}
        />
      ))}
    </>
  );
}
