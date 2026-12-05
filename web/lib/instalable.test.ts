import assert from "node:assert/strict";
import { test } from "node:test";
import { ALCANCE_APP, esIos, invitacion, manifest } from "./instalable.ts";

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

test("la invitación: instalar si el navegador lo ofrece, los pasos en el iPhone, nada si ya está o la ocultó", () => {
  const base = { instalada: false, oculta: false, hayAviso: false, ios: false };
  assert.equal(invitacion({ ...base, hayAviso: true }), "instalar");
  assert.equal(invitacion({ ...base, ios: true }), "iphone");
  assert.equal(invitacion(base), null);
  assert.equal(invitacion({ ...base, ios: true, instalada: true }), null);
  assert.equal(invitacion({ ...base, hayAviso: true, oculta: true }), null);
});

test("iPhone, iPad (que se presenta como Mac) y no un Mac de escritorio ni Android", () => {
  assert.equal(esIos("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X)", 5), true);
  assert.equal(esIos("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)", 5), true);
  assert.equal(esIos("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)", 0), false);
  assert.equal(esIos("Mozilla/5.0 (Linux; Android 15; Pixel 9)", 5), false);
});
