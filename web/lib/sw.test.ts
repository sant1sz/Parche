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
const rutaAbrir = contexto.rutaAbrir as (abrir: unknown) => string;
type Notificacion = { titulo: string; opciones: { body: string; tag?: string; renotify?: boolean; icon: string; data: { abrir: string } } };
const notificacionDe = contexto.notificacionDe as (texto: string | undefined) => Notificacion;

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

test("una notificación muestra la mesa y qué pasó, y la misma etiqueta reemplaza a la anterior", () => {
  const { titulo, opciones } = notificacionDe(
    JSON.stringify({ titulo: "Mesa 4", cuerpo: "Pago por confirmar", etiqueta: "mesa-4-pago", abrir: "/personal/mesas" }),
  );
  assert.equal(titulo, "Mesa 4");
  assert.equal(opciones.body, "Pago por confirmar");
  assert.equal(opciones.tag, "mesa-4-pago");
  assert.equal(opciones.renotify, true);
  assert.equal(opciones.icon, "/iconos/icono-192.png");
  assert.equal(opciones.data.abrir, "/personal/mesas");
});

test("un mensaje ilegible igual muestra una notificación genérica", () => {
  for (const texto of [undefined, "", "no es json", "null", JSON.stringify({ titulo: 4 })]) {
    const { titulo, opciones } = notificacionDe(texto);
    assert.equal(titulo, "Parche", String(texto));
    assert.equal(opciones.body, "Tienes un aviso nuevo.");
    assert.equal(opciones.tag, undefined);
    assert.equal(opciones.data.abrir, "/personal");
  }
});

test("al tocarla solo abre pantallas del personal", () => {
  assert.equal(rutaAbrir("/personal/mesas"), "/personal/mesas");
  assert.equal(rutaAbrir("/personal/cocina"), "/personal/cocina");
  assert.equal(rutaAbrir("/personal"), "/personal");
  for (const otra of ["https://otro.example/personal", "//otro.example/personal", "/m/token", "/personalizado", "/personal/../m/x", "javascript:alert(1)", 4, null]) {
    assert.equal(rutaAbrir(otra), "/personal", String(otra));
  }
});
