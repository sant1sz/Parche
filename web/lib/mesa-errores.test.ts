import assert from "node:assert/strict";
import { test } from "node:test";
import { ErrorApi, SIN_CONEXION } from "./api.ts";
import { MESA_NO_ENCONTRADA, mensajeMesaNoDisponible } from "./mesa-errores.ts";

test("un token de mesa con formato inválido (400) se ve igual que uno que no existe (404)", () => {
  const formatoInvalido = new ErrorApi(400, "VALIDACION", "Algunos datos de la solicitud no son válidos.", [
    { campo: "token", mensaje: "El código de la mesa no tiene un formato válido." },
  ]);
  const noExiste = new ErrorApi(404, "RECURSO_NO_ENCONTRADO", "No encontramos esta mesa. Pide ayuda al personal del lugar.");

  assert.equal(mensajeMesaNoDisponible(formatoInvalido), MESA_NO_ENCONTRADA);
  assert.equal(mensajeMesaNoDisponible(noExiste), MESA_NO_ENCONTRADA);
});

test("sin conexión se dice eso, no que la mesa no existe", () => {
  assert.equal(mensajeMesaNoDisponible(new ErrorApi(0, "SIN_CONEXION", SIN_CONEXION)), SIN_CONEXION);
  assert.equal(mensajeMesaNoDisponible(new Error("otra cosa")), SIN_CONEXION);
});

test("otros errores de la API se muestran con su mensaje", () => {
  const error = new ErrorApi(500, "ERROR_INTERNO", "Ocurrió un error inesperado. Intenta de nuevo en un momento.");
  assert.equal(mensajeMesaNoDisponible(error), error.message);
});
