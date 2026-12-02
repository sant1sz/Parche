// Pruebas con el ejecutor de Node (node --test), que corre TypeScript sin compilar.
import assert from "node:assert/strict";
import { afterEach, describe, test } from "node:test";
import { ErrorApi, SIN_CONEXION, errorDeRespuesta, pedirApi } from "./api.ts";

const fetchOriginal = globalThis.fetch;
afterEach(() => {
  globalThis.fetch = fetchOriginal;
});

function responder(status: number, tipo: string | null, cuerpo: string) {
  globalThis.fetch = async () =>
    new Response(status === 204 ? null : cuerpo, { status, headers: tipo ? { "content-type": tipo } : {} });
}

async function errorDe(promesa: Promise<unknown>): Promise<ErrorApi> {
  try {
    await promesa;
  } catch (e) {
    assert.ok(e instanceof ErrorApi, "debe ser ErrorApi");
    return e;
  }
  assert.fail("se esperaba un error");
}

describe("pedirApi", () => {
  test("una 404 en HTML de Next (el reenvío a /api no está activo) es falta de conexión", async () => {
    responder(404, "text/html; charset=utf-8", "<!DOCTYPE html><html>…</html>");
    const e = await errorDe(pedirApi("/mesas/abc"));
    assert.equal(e.status, 0);
    assert.equal(e.codigo, "SIN_CONEXION");
    assert.equal(e.message, "No pudimos conectar con el servidor. Intenta de nuevo en un momento.");
  });

  test("un 502 o 500 sin el cuerpo de la API (backend caído detrás del proxy) es falta de conexión", async () => {
    responder(500, "text/plain", "Internal Server Error");
    assert.equal((await errorDe(pedirApi("/auth/yo"))).message, SIN_CONEXION);
    responder(502, null, "");
    assert.equal((await errorDe(pedirApi("/auth/yo"))).codigo, "SIN_CONEXION");
  });

  test("sin red (fetch falla) es falta de conexión", async () => {
    globalThis.fetch = async () => {
      throw new TypeError("Failed to fetch");
    };
    assert.equal((await errorDe(pedirApi("/auth/yo"))).message, SIN_CONEXION);
  });

  test("un 200 que no es JSON no viene de la API", async () => {
    responder(200, "text/html", "<html></html>");
    assert.equal((await errorDe(pedirApi("/auth/yo"))).codigo, "SIN_CONEXION");
  });

  test("un error de la API conserva su estado, código, detalle y errores de campo", async () => {
    responder(
      400,
      "application/problem+json",
      JSON.stringify({
        status: 400,
        codigo: "VALIDACION",
        detail: "Algunos datos de la solicitud no son válidos.",
        errores: [{ campo: "nombre", mensaje: "Escribe tu nombre." }],
      }),
    );
    const e = await errorDe(pedirApi("/mesas/x/comensales", { method: "POST", body: "{}" }));
    assert.equal(e.status, 400);
    assert.equal(e.codigo, "VALIDACION");
    assert.equal(e.message, "Algunos datos de la solicitud no son válidos.");
    assert.deepEqual(e.errores, [{ campo: "nombre", mensaje: "Escribe tu nombre." }]);
  });

  test("una respuesta correcta devuelve el JSON, y 204 devuelve undefined", async () => {
    responder(200, "application/json", JSON.stringify({ numero: 4 }));
    assert.deepEqual(await pedirApi("/mesas/x"), { numero: 4 });
    responder(204, null, "");
    assert.equal(await pedirApi("/comensal/salir", { method: "POST" }), undefined);
  });
});

describe("errorDeRespuesta", () => {
  test("un JSON que no tiene la forma del error de la API es falta de conexión", () => {
    assert.equal(errorDeRespuesta(404, "application/json", JSON.stringify({ error: "Not Found" })).codigo, "SIN_CONEXION");
    assert.equal(errorDeRespuesta(500, "application/json", "no es json").codigo, "SIN_CONEXION");
  });
});
