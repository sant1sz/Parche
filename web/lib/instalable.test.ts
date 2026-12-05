import assert from "node:assert/strict";
import { test } from "node:test";
import { ALCANCE_APP, DIAS_OCULTA, esIos, invitacion, manifest, sigueOculta } from "./instalable.ts";

test("el manifest es de la app del personal: empieza en /personal, standalone y con los íconos", () => {
  const m = manifest();
  assert.equal(m.start_url, "/personal");
  assert.equal(m.scope, ALCANCE_APP);
  // El navegador ignora un alcance que no contiene al start_url (la comparación es de prefijo).
  assert.ok(m.start_url.startsWith(m.scope));
  assert.equal(m.display, "standalone");
  assert.match(m.theme_color, /^#[0-9A-F]{6}$/i);
  assert.deepEqual(
    m.icons.map((i) => `${i.sizes} ${i.purpose}`),
    ["192x192 any", "512x512 any", "512x512 maskable"],
  );
});

test("la invitación: instalar si el navegador lo ofrece, los pasos en el iPhone, nada si ya está o no se puede", () => {
  const base = { instalada: false, oculta: false, hayAviso: false, ios: false };
  const nada = { tarjeta: null, enlace: false };
  assert.deepEqual(invitacion({ ...base, hayAviso: true }), { tarjeta: "instalar", enlace: false });
  assert.deepEqual(invitacion({ ...base, ios: true }), { tarjeta: "iphone", enlace: false });
  assert.deepEqual(invitacion(base), nada);
  assert.deepEqual(invitacion({ ...base, ios: true, instalada: true }), nada);
  assert.deepEqual(invitacion({ ...base, hayAviso: true, instalada: true, oculta: true }), nada);
});

test("con \"Ahora no\", el enlace \"Instalar en el celular\" en vez de la tarjeta, si se puede instalar", () => {
  const base = { instalada: false, oculta: true, hayAviso: false, ios: false };
  assert.deepEqual(invitacion({ ...base, hayAviso: true }), { tarjeta: null, enlace: true });
  assert.deepEqual(invitacion({ ...base, ios: true }), { tarjeta: null, enlace: true });
  assert.deepEqual(invitacion(base), { tarjeta: null, enlace: false });
});

test("\"Ahora no\" dura 7 días", () => {
  const DIA = 24 * 60 * 60 * 1000;
  const tocado = Date.UTC(2026, 11, 1, 15, 0);
  assert.equal(DIAS_OCULTA, 7);
  assert.equal(sigueOculta(null, tocado), false);
  assert.equal(sigueOculta(String(tocado), tocado), true);
  assert.equal(sigueOculta(String(tocado), tocado + 7 * DIA - 1), true);
  assert.equal(sigueOculta(String(tocado), tocado + 7 * DIA), false);
  // Lo que guardaba la versión anterior ("1") o algo que no es una hora, y un reloj que se atrasó.
  assert.equal(sigueOculta("1", tocado), false);
  assert.equal(sigueOculta("x", tocado), false);
  assert.equal(sigueOculta(String(tocado + DIA), tocado), false);
});

test("iPhone, iPad (que se presenta como Mac) y no un Mac de escritorio ni Android", () => {
  assert.equal(esIos("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X)", 5), true);
  assert.equal(esIos("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)", 5), true);
  assert.equal(esIos("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)", 0), false);
  assert.equal(esIos("Mozilla/5.0 (Linux; Android 15; Pixel 9)", 5), false);
});
