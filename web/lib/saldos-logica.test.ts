import assert from "node:assert/strict";
import { test } from "node:test";
import { darPorPerdidoPara, faltaDe, mismosPendientes } from "./saldos-logica.ts";

test("lo que falta suma lo sin pagar y lo que espera confirmación", () => {
  assert.equal(faltaDe({ pendiente: 18_000, porConfirmar: 3_500 }), 21_500);
});

test("dar por perdido: solo el dueño y solo con algo sin pagar", () => {
  assert.equal(darPorPerdidoPara("MESERO", { pendiente: 18_000, porConfirmar: 0 }), null);
  assert.equal(darPorPerdidoPara("DUENO", { pendiente: 18_000, porConfirmar: 0 }), "ofrecer");
  assert.equal(darPorPerdidoPara("DUENO", { pendiente: 0, porConfirmar: 3_500 }), null);
});

test("los pendientes son los mismos aunque cambie el orden; un pedido o un pago nuevo los cambia", () => {
  const vistos = { sinPagar: [{ nombre: "Ana", monto: 18_000 }, { nombre: "Beto", monto: 3_500 }], pagosPorConfirmar: 0, pedidosSinEntregar: 1 };
  assert.equal(mismosPendientes(vistos, { ...vistos, sinPagar: [...vistos.sinPagar].reverse() }), true);
  assert.equal(mismosPendientes(vistos, { ...vistos, sinPagar: [{ nombre: "Ana", monto: 21_500 }, { nombre: "Beto", monto: 3_500 }] }), false);
  assert.equal(mismosPendientes(vistos, { ...vistos, pagosPorConfirmar: 1 }), false);
  assert.equal(mismosPendientes(vistos, { ...vistos, pedidosSinEntregar: 2 }), false);
});

test("con pagos por confirmar, primero se resuelven", () => {
  assert.equal(darPorPerdidoPara("DUENO", { pendiente: 18_000, porConfirmar: 3_500 }), "porConfirmar");
  assert.equal(darPorPerdidoPara("MESERO", { pendiente: 18_000, porConfirmar: 3_500 }), null);
});
