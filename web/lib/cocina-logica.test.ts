import assert from "node:assert/strict";
import { test } from "node:test";
import type { Cocina, PedidoCocina } from "./cocina.ts";
import { accionSigueValida, espera, idsNuevos, llegaronNuevos, segundosParaEnviar, textoDelEstado, tituloDeLaPestana } from "./cocina-logica.ts";

function pedido(id: number, estado: PedidoCocina["estado"], cancelado = false): PedidoCocina {
  return { id, idSesion: 1, numeroMesa: 4, estado, visibleDesde: "2026-12-03T12:00:00Z", listoEn: null, cancelado, lineas: [] };
}

const cocina = (pedidos: PedidoCocina[], listos: PedidoCocina[] = []): Cocina => ({
  mesas: [{ idSesion: 1, numero: 4, pedidos }],
  listos,
});

test("el estado siempre se escribe", () => {
  assert.equal(textoDelEstado("RECIBIDO", false), "Nuevo");
  assert.equal(textoDelEstado("EN_PREPARACION", false), "Preparando");
  assert.equal(textoDelEstado("LISTO", false), "Listo");
  assert.equal(textoDelEstado("CANCELADO", true), "Cancelado");
  assert.equal(textoDelEstado("EN_PREPARACION", true), "Cancelado");
});

test("nuevos son los recibidos sin cancelar", () => {
  assert.deepEqual(idsNuevos(cocina([pedido(1, "RECIBIDO"), pedido(2, "EN_PREPARACION"), pedido(3, "CANCELADO", true)])), [1]);
});

test("el aviso suena solo por pedidos nuevos que no estaban; en la primera carga, por ninguno", () => {
  const antes = cocina([pedido(1, "RECIBIDO")]);
  assert.deepEqual(llegaronNuevos(null, antes), [], "al abrir la pantalla no suena por lo que ya había");
  const despues = cocina([pedido(1, "RECIBIDO"), pedido(2, "RECIBIDO"), pedido(3, "EN_PREPARACION")]);
  assert.deepEqual(llegaronNuevos(new Set([1]), despues), [2]);
  assert.deepEqual(llegaronNuevos(new Set([1, 2]), despues), []);
});

test("el título de la pestaña cuenta los nuevos", () => {
  assert.equal(tituloDeLaPestana(null), "Cocina");
  assert.equal(tituloDeLaPestana(cocina([pedido(2, "EN_PREPARACION")])), "Cocina");
  assert.equal(tituloDeLaPestana(cocina([pedido(1, "RECIBIDO"), pedido(2, "RECIBIDO")])), "(2) Cocina");
});

test("la cuenta regresiva de Deshacer", () => {
  assert.equal(segundosParaEnviar(10_000, 5_000), 5);
  assert.equal(segundosParaEnviar(10_000, 9_100), 1);
  assert.equal(segundosParaEnviar(10_000, 10_000), 0);
  assert.equal(segundosParaEnviar(10_000, 12_000), 0);
});

test("cuánto lleva, corto para leerse de lejos", () => {
  const desde = "2026-12-03T12:00:00Z";
  const t = (min: number) => Date.parse(desde) + min * 60_000;
  assert.equal(espera(desde, t(0.5)), "ahora");
  assert.equal(espera(desde, t(6)), "6 min");
  assert.equal(espera(desde, t(60)), "1 h");
  assert.equal(espera(desde, t(65)), "1 h 5 min");
  assert.equal(espera(desde, t(-2)), "ahora");
});

test("un Listo o un Entregado pendiente deja de valer si el pedido cambió o se canceló", () => {
  const listo = { ...pedido(9, "LISTO"), listoEn: "2026-12-03T12:05:00Z" };
  const c = cocina([pedido(1, "RECIBIDO"), pedido(2, "EN_PREPARACION"), pedido(3, "EN_PREPARACION", true)], [listo]);
  assert.equal(accionSigueValida(c, 1, "listo"), true);
  assert.equal(accionSigueValida(c, 2, "listo"), true);
  assert.equal(accionSigueValida(c, 3, "listo"), false, "el mesero lo canceló");
  assert.equal(accionSigueValida(c, 9, "listo"), false, "ya está listo");
  assert.equal(accionSigueValida(c, 9, "entregado"), true);
  assert.equal(accionSigueValida(c, 2, "entregado"), false);
  assert.equal(accionSigueValida(c, 42, "listo"), false, "ya no está en la pantalla");
});
