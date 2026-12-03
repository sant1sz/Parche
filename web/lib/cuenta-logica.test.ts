import assert from "node:assert/strict";
import { test } from "node:test";
import type { CuentaComensal, ParteCuenta } from "./cuenta.ts";
import {
  avisoDeMiParte,
  estadoDeParte,
  leerPesos,
  montoDe,
  partesPendientes,
  propinaMaxima,
  propinaSugerida,
} from "./cuenta-logica.ts";

function parte(id: number, nombre: string, consumo: number, cobertura: ParteCuenta["cobertura"] = null, yo = false): ParteCuenta {
  return { idComensal: id, nombre, orden: id, yo, retirado: false, consumo, lineas: [], cobertura };
}

function cuenta(partes: ParteCuenta[]): CuentaComensal {
  return { estado: "ABIERTA", idYo: 1, demo: true, partes, totalMesa: 0, pagado: 0, porConfirmar: 0, pendiente: 0, breb: null };
}

test("la propina sugerida es el 10 % redondeado a $100, y el tope el 30 % o $10.000", () => {
  assert.equal(propinaSugerida(18_000), 1_800);
  assert.equal(propinaSugerida(25_500), 2_600);
  assert.equal(propinaSugerida(3_500), 400);
  assert.equal(propinaMaxima(18_000), 10_000);
  assert.equal(propinaMaxima(100_000), 30_000);
});

test("partes pendientes y lo que suman las elegidas", () => {
  const c = cuenta([
    parte(1, "Ana", 18_000, null, true),
    parte(2, "Beto", 7_000, { idPago: 9, estado: "AVISADO", metodo: "BREB", idPagador: 2, pagador: "Beto" }),
    parte(3, "Caro", 0),
    parte(4, "Dani", 3_500),
  ]);
  assert.deepEqual(partesPendientes(c).map((p) => p.nombre), ["Ana", "Dani"]);
  assert.equal(montoDe(c, new Set([1, 4])), 21_500);
});

test("el estado de cada parte, con quién pagó si fue otra persona", () => {
  assert.equal(estadoDeParte(parte(1, "Ana", 18_000)), "Sin pagar");
  assert.equal(estadoDeParte(parte(3, "Caro", 0)), "Sin consumo");
  assert.equal(
    estadoDeParte(parte(1, "Ana", 18_000, { idPago: 1, estado: "AVISADO", metodo: "BREB", idPagador: 1, pagador: "Ana" })),
    "Pago por confirmar",
  );
  assert.equal(
    estadoDeParte(parte(4, "Caro", 3_500, { idPago: 2, estado: "CONFIRMADO", metodo: "EFECTIVO", idPagador: 2, pagador: "Beto" })),
    "Pagado, pagó Beto",
  );
});

test("el aviso de la propia parte: quién la pagó y si falta confirmar", () => {
  assert.equal(avisoDeMiParte(cuenta([parte(1, "Ana", 18_000, null, true)])), null);
  const porBeto = (estado: "AVISADO" | "CONFIRMADO") =>
    cuenta([parte(1, "Ana", 18_000, { idPago: 3, estado, metodo: "BREB", idPagador: 2, pagador: "Beto" }, true)]);
  assert.equal(avisoDeMiParte(porBeto("CONFIRMADO")), "Beto pagó tu parte.");
  assert.equal(avisoDeMiParte(porBeto("AVISADO")), "Beto pagó tu parte. Falta que el mesero lo confirme.");
  const propia = cuenta([parte(1, "Ana", 18_000, { idPago: 3, estado: "CONFIRMADO", metodo: "BREB", idPagador: 1, pagador: "Ana" }, true)]);
  assert.equal(avisoDeMiParte(propia), "Pagaste tu parte.");
});

test("Otro valor: pesos enteros, se aceptan puntos y el signo", () => {
  assert.equal(leerPesos("2500"), 2_500);
  assert.equal(leerPesos("$2.500"), 2_500);
  assert.equal(leerPesos("0"), 0);
  assert.equal(leerPesos("2,5"), null);
  assert.equal(leerPesos("-100"), null);
  assert.equal(leerPesos(""), null);
});
