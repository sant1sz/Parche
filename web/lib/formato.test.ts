import assert from "node:assert/strict";
import { test } from "node:test";
import { cuandoFue, cuandoFueCorto, esMontoValido, formatearPesos, hace } from "./formato.ts";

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

// Fechas de prueba en hora de Colombia (UTC-5, sin horario de verano). "Ahora": viernes 4 de diciembre de
// 2026, 10:00 a. m.
const AHORA = Date.parse("2026-12-04T10:00:00-05:00");
// Intl puede usar espacios duros: se comparan como espacios normales.
const normal = (texto: string) => texto.replace(/\s/g, " ");

test("hace: minutos y horas", () => {
  assert.equal(hace("2026-12-04T09:59:40-05:00", AHORA), "hace un momento");
  assert.equal(hace("2026-12-04T09:20:00-05:00", AHORA), "hace 40 min");
  assert.equal(hace("2026-12-04T08:00:00-05:00", AHORA), "hace 2 h");
  assert.equal(hace("2026-12-04T07:50:00-05:00", AHORA), "hace 2 h 10 min");
});

test("cuándo fue: en las últimas 24 h, hace cuánto", () => {
  assert.equal(cuandoFue("2026-12-03T23:02:00-05:00", AHORA), "hace 10 h 58 min");
  assert.equal(cuandoFue("2026-12-03T10:00:01-05:00", AHORA), "hace 23 h 59 min");
});

test("cuándo fue: pasadas 24 h, el día y la hora; pasada una semana, la fecha", () => {
  assert.equal(normal(cuandoFue("2026-12-03T10:00:00-05:00", AHORA)), "el jueves a las 10:00 a. m.");
  assert.equal(normal(cuandoFue("2026-12-02T16:58:00-05:00", AHORA)), "el miércoles a las 4:58 p. m.");
  assert.equal(normal(cuandoFue("2026-11-28T23:02:00-05:00", AHORA)), "el sábado a las 11:02 p. m.");
  // El mismo día de la semana que hoy, hace 7 días, ya es fecha: "el viernes" se confundiría con hoy.
  assert.equal(normal(cuandoFue("2026-11-27T23:59:00-05:00", AHORA)), "el 27 de noviembre a las 11:59 p. m.");
  assert.equal(normal(cuandoFue("2026-11-20T13:05:00-05:00", AHORA)), "el 20 de noviembre a la 1:05 p. m.");
});

test("cuándo fue: el día es el de Colombia, aunque en UTC ya sea otro", () => {
  // 11:30 p. m. del miércoles en Colombia es jueves en UTC.
  assert.equal(normal(cuandoFue("2026-12-02T23:30:00-05:00", AHORA)), "el miércoles a las 11:30 p. m.");
});

test("cuándo fue, corto, para una línea", () => {
  assert.equal(cuandoFueCorto("2026-12-04T09:20:00-05:00", AHORA), "hace 40 min");
  assert.equal(cuandoFueCorto("2026-12-04T07:50:00-05:00", AHORA), "hace 2 h");
  assert.equal(cuandoFueCorto("2026-12-03T10:00:00-05:00", AHORA), "jueves");
  assert.equal(cuandoFueCorto("2026-11-20T13:05:00-05:00", AHORA), "20 nov");
  assert.equal(cuandoFueCorto("2026-11-05T13:05:00-05:00", AHORA), "5 nov");
});
