import assert from "node:assert/strict";
import { test } from "node:test";
import { esMontoValido, formatearPesos } from "./formato.ts";

// Intl usa un espacio duro entre "$" y el número en algunos entornos: se compara sin espacios.
const sinEspacios = (texto: string) => texto.replace(/\s/g, "");

test("los montos se muestran en pesos con punto de miles", () => {
  assert.equal(sinEspacios(formatearPesos(14_000)), "$14.000");
  assert.equal(sinEspacios(formatearPesos(0)), "$0");
  assert.equal(sinEspacios(formatearPesos(1_250_500)), "$1.250.500");
});

test("un monto que no llegó o no es un número nunca se muestra como $NaN", () => {
  for (const valor of [undefined, null, Number.NaN, Number.POSITIVE_INFINITY]) {
    assert.equal(formatearPesos(valor), "—");
  }
  assert.equal(formatearPesos("23000" as unknown as number), "—");
});

test("esMontoValido acepta solo números finitos", () => {
  assert.equal(esMontoValido(23_000), true);
  assert.equal(esMontoValido(undefined), false);
  assert.equal(esMontoValido(Number.NaN), false);
  assert.equal(esMontoValido("23000"), false);
});
