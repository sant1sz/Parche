import assert from "node:assert/strict";
import { test } from "node:test";
import { notaParaMostrar } from "./nota.ts";

test("la nota se muestra con la primera letra en mayúscula y el resto tal cual", () => {
  assert.equal(notaParaMostrar("sin cebolla"), "Sin cebolla");
  assert.equal(notaParaMostrar("ñapa de ají"), "Ñapa de ají");
  assert.equal(notaParaMostrar("ácida, sin hielo"), "Ácida, sin hielo");
  assert.equal(notaParaMostrar("Sin azúcar"), "Sin azúcar");
  assert.equal(notaParaMostrar("bien asado, SIN sal"), "Bien asado, SIN sal");
  assert.equal(notaParaMostrar("  sin hielo "), "Sin hielo");
});

test("sin nota no se muestra nada", () => {
  assert.equal(notaParaMostrar(null), null);
  assert.equal(notaParaMostrar(undefined), null);
  assert.equal(notaParaMostrar("   "), null);
});
