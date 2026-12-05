import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import vm from "node:vm";

// public/sw.js no es un módulo: se carga en un contexto aparte con un `self` falso y se prueban sus
// funciones de arriba, que quedan como globales del contexto.
const codigo = readFileSync(new URL("../public/sw.js", import.meta.url), "utf8");
const contexto = vm.createContext({ self: { addEventListener() {} }, URL, Headers, Response });
vm.runInContext(codigo, contexto);
const reglaDe = contexto.reglaDe as (url: string, origen: string, modo: string) => string;
const estaticosDe = contexto.estaticosDe as (html: string) => string[];

const ORIGEN = "https://parche.example";

test("nunca interviene en /api/: ni datos, ni el canal en vivo, ni la cuenta", () => {
  for (const ruta of ["/api/personal/mesas", "/api/personal/en-vivo", "/api/mesa/abc/cuenta", "/api/static/x.js"]) {
    assert.equal(reglaDe(ORIGEN + ruta, ORIGEN, "cors"), "ninguna", ruta);
    assert.equal(reglaDe(ORIGEN + ruta, ORIGEN, "navigate"), "ninguna", ruta);
  }
});

test("solo guarda archivos con hash de Next y los íconos", () => {
  assert.equal(reglaDe(`${ORIGEN}/_next/static/chunks/abc123.js`, ORIGEN, "no-cors"), "estatico");
  assert.equal(reglaDe(`${ORIGEN}/_next/static/media/bricolage.woff2`, ORIGEN, "cors"), "estatico");
  assert.equal(reglaDe(`${ORIGEN}/iconos/icono-192.png`, ORIGEN, "no-cors"), "icono");
  // Lo que Next arma en cada petición (imágenes, datos de navegación) no se guarda.
  assert.equal(reglaDe(`${ORIGEN}/_next/image?url=x`, ORIGEN, "no-cors"), "ninguna");
  assert.equal(reglaDe(`${ORIGEN}/personal/mesas?_rsc=1`, ORIGEN, "cors"), "ninguna");
  assert.equal(reglaDe(`${ORIGEN}/sw.js`, ORIGEN, "same-origin"), "ninguna");
});

test("las pantallas del personal van a la red; las del comensal ni se tocan", () => {
  assert.equal(reglaDe(`${ORIGEN}/personal`, ORIGEN, "navigate"), "pagina");
  assert.equal(reglaDe(`${ORIGEN}/personal/mesas/4`, ORIGEN, "navigate"), "pagina");
  assert.equal(reglaDe(`${ORIGEN}/m/token-mesa`, ORIGEN, "navigate"), "ninguna");
  assert.equal(reglaDe(`${ORIGEN}/personalizado`, ORIGEN, "navigate"), "ninguna");
});

test("otros orígenes, aunque la ruta se parezca, no se tocan", () => {
  assert.equal(reglaDe("https://cdn.example/_next/static/x.js", ORIGEN, "no-cors"), "ninguna");
  assert.equal(reglaDe("https://otro.example/personal", ORIGEN, "navigate"), "ninguna");
});

test("encuentra los archivos que usa la página Sin conexión, sin repetir", () => {
  const html = `<link rel="stylesheet" href="/_next/static/css/a1.css"/><script src="/_next/static/chunks/b2.js"></script>
    <script>self.__next_f.push([1,"\\"/_next/static/chunks/c3.js\\""])</script><script src="/_next/static/chunks/b2.js"></script>`;
  assert.deepEqual([...estaticosDe(html)], ["/_next/static/css/a1.css", "/_next/static/chunks/b2.js", "/_next/static/chunks/c3.js"]);
});
