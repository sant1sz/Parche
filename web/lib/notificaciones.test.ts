import assert from "node:assert/strict";
import { test } from "node:test";
import { claveComoBytes, comoDesbloquear, estadoNotificaciones, mismaClave, QUE_LE_LLEGA } from "./notificaciones.ts";

const base = { clave: "BCVx", soportado: true, ios: false, instalada: false, permiso: "default" as const, suscrita: false };

test("sin clave del servidor, la tarjeta no aparece", () => {
  assert.equal(estadoNotificaciones({ ...base, clave: null }), "oculta");
  assert.equal(estadoNotificaciones({ ...base, clave: null, ios: true }), "oculta");
});

test("en el iPhone, primero instalar; instalada, se activan", () => {
  // Safari en una pestaña no tiene PushManager: no se mira el soporte.
  assert.equal(estadoNotificaciones({ ...base, ios: true, soportado: false }), "instalar-primero");
  assert.equal(estadoNotificaciones({ ...base, ios: true, instalada: true }), "activar");
});

test("activar, bloqueadas y activas", () => {
  assert.equal(estadoNotificaciones(base), "activar");
  assert.equal(estadoNotificaciones({ ...base, soportado: false }), "oculta");
  assert.equal(estadoNotificaciones({ ...base, permiso: "denied" }), "bloqueadas");
  assert.equal(estadoNotificaciones({ ...base, permiso: "granted", suscrita: true }), "activas");
  // Con permiso pero sin suscripción (por ejemplo, cambiaron las claves): se activan otra vez.
  assert.equal(estadoNotificaciones({ ...base, permiso: "granted" }), "activar");
});

test("lo que le llega a cada rol y dónde desbloquearlas", () => {
  assert.match(QUE_LE_LLEGA.MESERO, /llamados/);
  assert.match(QUE_LE_LLEGA.COCINA, /pedido nuevo/);
  assert.match(QUE_LE_LLEGA.DUENO, /mesero y lo de la cocina/);
  assert.match(comoDesbloquear(true), /Ajustes > Notificaciones > Parche/);
  assert.match(comoDesbloquear(false), /ajustes del sitio/);
});

test("la clave VAPID en bytes, y si la suscripción se hizo con ella", () => {
  // La clave pública del ejemplo del RFC 8291: 65 bytes, el primero 0x04.
  const clave = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
  const bytes = claveComoBytes(clave);
  assert.equal(bytes.length, 65);
  assert.equal(bytes[0], 4);
  assert.equal(mismaClave(bytes.buffer, clave), true);
  const otra = new Uint8Array(bytes);
  otra[64] ^= 1;
  assert.equal(mismaClave(otra.buffer, clave), false);
  assert.equal(mismaClave(null, clave), false);
});
