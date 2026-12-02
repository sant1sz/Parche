import assert from "node:assert/strict";
import { test } from "node:test";
import { seccionActiva } from "./seccion-activa.ts";

const ALTO = 664;
const LINEA = 150;

test("lejos del final, la activa es la última sección que pasó la línea de lectura", () => {
  assert.equal(seccionActiva({ tops: [-900, -100, 140, 700, 1400], alto: ALTO, restante: 2000, linea: LINEA }), 2);
  assert.equal(seccionActiva({ tops: [80, 700, 1400], alto: ALTO, restante: 2000, linea: LINEA }), 0);
  assert.equal(seccionActiva({ tops: [200, 700], alto: ALTO, restante: 2000, linea: LINEA }), 0);
});

test("al llegar al final de la página, la activa es la última aunque no haya subido hasta la línea", () => {
  // Postres empieza a 420 px: nunca llega a 150 porque la página se acaba.
  assert.equal(seccionActiva({ tops: [-2000, -900, -300, 220, 420], alto: ALTO, restante: 0, linea: LINEA }), 4);
});

test("con las últimas secciones cortas, se activan en orden al bajar, sin saltarse la penúltima", () => {
  // Simula el scroll de los últimos 500 px: cada sección sube lo mismo que baja la página.
  const inicio = [-1500, -400, 200, 320, 440]; // tops con 500 px por recorrer
  const vistas: number[] = [];
  for (let avance = 0; avance <= 500; avance += 10) {
    const tops = inicio.map((t) => t - avance);
    vistas.push(seccionActiva({ tops, alto: ALTO, restante: 500 - avance, linea: LINEA }));
  }
  const orden = vistas.filter((v, i) => i === 0 || v !== vistas[i - 1]);
  assert.deepEqual(orden, [1, 2, 3, 4]);
  assert.equal(vistas.at(-1), 4);
});

test("medidas raras no rompen el cálculo", () => {
  assert.equal(seccionActiva({ tops: [], alto: ALTO, restante: 0, linea: LINEA }), 0);
  // Rebote del scroll en iOS: "restante" negativo cuenta como el final.
  assert.equal(seccionActiva({ tops: [300, 600], alto: ALTO, restante: -3, linea: LINEA }), 1);
});
