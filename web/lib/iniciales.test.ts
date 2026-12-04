import assert from "node:assert/strict";
import { test } from "node:test";
import { iniciales } from "./iniciales.ts";

test("las partículas en medio del nombre no cuentan para las iniciales", () => {
  assert.equal(iniciales("Juan de la Cruz"), "JC");
  assert.equal(iniciales("María del Carmen"), "MC");
  assert.equal(iniciales("Pedro de los Ríos"), "PR");
  assert.equal(iniciales("Juan y María"), "JM");
  assert.equal(iniciales("Ana e Isabel"), "AI");
  assert.equal(iniciales("Juan De La Cruz"), "JC");
});

test("la primera palabra siempre cuenta, aunque sea una partícula", () => {
  assert.equal(iniciales("De la Torre"), "DT");
  assert.equal(iniciales("La Mona"), "LM");
});

test("nombres comunes", () => {
  assert.equal(iniciales("Beto"), "B");
  assert.equal(iniciales("María José"), "MJ");
  assert.equal(iniciales("Ana María Restrepo"), "AM");
  assert.equal(iniciales("ñoño"), "Ñ");
  assert.equal(iniciales("Álvaro Uribe"), "ÁU");
  assert.equal(iniciales("  Beto   Pérez "), "BP");
  assert.equal(iniciales(""), "?");
});

test("los signos no son iniciales: la parte aparte lleva su número", () => {
  assert.equal(iniciales("Ana (2)"), "A2");
  assert.equal(iniciales("Doña Marta (3)"), "DM");
  assert.equal(iniciales("¡Beto!"), "B");
  assert.equal(iniciales("Beto -"), "B");
  assert.equal(iniciales("(2)"), "2");
  assert.equal(iniciales("—"), "?");
});
