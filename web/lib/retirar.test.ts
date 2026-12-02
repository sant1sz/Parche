import assert from "node:assert/strict";
import { test } from "node:test";
import { avisoAlQuitar } from "./retirar.ts";

test("con pedidos de alguien confirmado, avisa el monto y que sigue en la cuenta", () => {
  assert.equal(
    avisoAlQuitar({ nombre: "Juan", confirmado: true, totalPedido: 23_000 }),
    "Juan tiene $23.000 en pedidos. Seguirán en la cuenta de la mesa.",
  );
});

test("con pedidos de alguien sin confirmar, avisa que se cancelan", () => {
  assert.equal(
    avisoAlQuitar({ nombre: "Ana", confirmado: false, totalPedido: 7_000 }),
    "Ana tiene $7.000 en pedidos sin confirmar. Se cancelarán: la cocina todavía no los ve.",
  );
});

test("sin pedidos no hay aviso", () => {
  assert.equal(avisoAlQuitar({ nombre: "Beto", confirmado: true, totalPedido: 0 }), null);
});
