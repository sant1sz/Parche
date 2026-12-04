import assert from "node:assert/strict";
import { test } from "node:test";
import { MARGEN_QR, trazoDelQr } from "./qr.ts";

test("cada tramo oscuro de una fila es un rectángulo, corrido por el margen", () => {
  const { lado, trazo } = trazoDelQr(["110", "011", "000"], 1);
  assert.equal(lado, 5);
  assert.equal(trazo, "M1 1h2v1h-2zM2 2h2v1h-2z");
});

test("el margen por omisión es de 4 módulos y una fila clara no dibuja nada", () => {
  const { lado, trazo } = trazoDelQr(["0", "1"]);
  assert.equal(MARGEN_QR, 4);
  assert.equal(lado, 2 + 8);
  assert.equal(trazo, "M4 5h1v1h-1z");
});

test("tramos separados en la misma fila", () => {
  assert.equal(trazoDelQr(["10101"], 0).trazo, "M0 0h1v1h-1zM2 0h1v1h-1zM4 0h1v1h-1z");
});
