import assert from "node:assert/strict";
import { test } from "node:test";
import { avisoAlQuitar } from "./retirar.ts";

test("con pedidos de alguien confirmado, avisa el monto y que sigue en la cuenta", () => {
  assert.equal(
    avisoAlQuitar({ nombre: "Juan", confirmado: true, totalPedido: 23_000, totalCarrito: 0 }),
    "Juan tiene $23.000 en pedidos. Seguirán en la cuenta de la mesa.",
  );
});

test("con pedidos de alguien sin confirmar, avisa que se cancelan", () => {
  assert.equal(
    avisoAlQuitar({ nombre: "Ana", confirmado: false, totalPedido: 7_000, totalCarrito: 0 }),
    "Ana tiene $7.000 en pedidos sin confirmar. Se cancelarán: la cocina todavía no los ve.",
  );
});

test("el carrito sin enviar se menciona: solo, o después de los pedidos", () => {
  assert.equal(
    avisoAlQuitar({ nombre: "Juan", confirmado: true, totalPedido: 0, totalCarrito: 40_000 }),
    "Juan tiene $40.000 en el carrito sin enviar. Se descarta: no llega a la cocina.",
  );
  assert.equal(
    avisoAlQuitar({ nombre: "Juan", confirmado: true, totalPedido: 23_000, totalCarrito: 8_000 }),
    "Juan tiene $23.000 en pedidos. Seguirán en la cuenta de la mesa. Lo que tiene en el carrito sin enviar ($8.000) se descarta.",
  );
});

test("sin pedidos ni carrito no hay aviso", () => {
  assert.equal(avisoAlQuitar({ nombre: "Beto", confirmado: true, totalPedido: 0, totalCarrito: 0 }), null);
});

test("si el monto no llega o no es un número, el aviso es genérico y nunca dice $NaN", () => {
  assert.equal(
    avisoAlQuitar({ nombre: "Beto", confirmado: true }),
    "Beto tiene pedidos. Seguirán en la cuenta de la mesa.",
  );
  assert.equal(
    avisoAlQuitar({ nombre: "Beto", confirmado: true, totalPedido: Number.NaN, totalCarrito: Number.NaN }),
    "Beto tiene pedidos. Seguirán en la cuenta de la mesa.",
  );
  assert.equal(
    avisoAlQuitar({ nombre: "Ana", confirmado: false, totalPedido: null }),
    "Ana tiene pedidos sin confirmar. Se cancelarán: la cocina todavía no los ve.",
  );
});

test("sin el monto de pedidos pero con carrito, no afirma que tenga pedidos", () => {
  assert.equal(
    avisoAlQuitar({ nombre: "Beto", confirmado: false, totalPedido: undefined, totalCarrito: 5_000 }),
    "Beto tiene $5.000 en el carrito sin enviar. Se descarta: no llega a la cocina. Si tiene pedidos enviados, se cancelarán.",
  );
});
