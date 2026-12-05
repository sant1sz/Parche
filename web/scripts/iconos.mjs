// Genera los íconos de la app instalable (public/iconos/*.png) a partir de la página /diseno/icono, que
// los dibuja en canvas con los tokens y la fuente del sitio (docs/diseno, "App instalable"). Usa un Edge o Chrome
// sin interfaz por el protocolo de depuración: sin dependencias. Los PNG quedan en el repositorio; se
// vuelven a generar solo si cambia el diseño del ícono.
//
// Uso, con la web corriendo (npm run dev o npm start):
//   node scripts/iconos.mjs [url-de-la-web] [puerto-de-depuracion]
// El navegador tiene que estar abierto con --remote-debugging-port (por defecto 9222).

import { mkdirSync, writeFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const web = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const destino = resolve(web, "public/iconos");
const [base = "http://localhost:3000", puerto = "9222"] = process.argv.slice(2);

const version = await (await fetch(`http://127.0.0.1:${puerto}/json/version`)).json();
const ws = new WebSocket(version.webSocketDebuggerUrl);
let id = 0;
const pendientes = new Map();
ws.onmessage = (ev) => {
  const m = JSON.parse(ev.data);
  if (m.id && pendientes.has(m.id)) {
    pendientes.get(m.id)(m.result ?? m.error);
    pendientes.delete(m.id);
  }
};
await new Promise((ok) => (ws.onopen = ok));
const enviar = (method, params = {}, sessionId) =>
  new Promise((ok) => {
    const n = ++id;
    pendientes.set(n, ok);
    ws.send(JSON.stringify({ id: n, method, params, ...(sessionId ? { sessionId } : {}) }));
  });

const { targetId } = await enviar("Target.createTarget", { url: "about:blank" });
const { sessionId } = await enviar("Target.attachToTarget", { targetId, flatten: true });
await enviar("Page.enable", {}, sessionId);
await enviar("Emulation.setDeviceMetricsOverride", { width: 1600, height: 1200, deviceScaleFactor: 1, mobile: false }, sessionId);
await enviar("Page.navigate", { url: `${base}/diseno/icono` }, sessionId);

const evaluar = async (expresion) =>
  (await enviar("Runtime.evaluate", { expression: expresion, returnByValue: true, awaitPromise: true }, sessionId)).result?.value;

// Espera a que la página dibuje los íconos, ya con su fuente: sin Bricolage, la letra saldría en otra.
for (let i = 0; i < 100; i++) {
  if (await evaluar(`document.body?.dataset.iconosListos === "true"`)) break;
  await new Promise((ok) => setTimeout(ok, 100));
}
const iconos = await evaluar(
  `[...document.querySelectorAll("canvas[data-lado]")].map((c) => ({ id: c.id, lado: c.width, alto: c.dataset.alto, fuente: c.dataset.fuente, png: c.toDataURL("image/png") }))`,
);
if (!iconos?.length) throw new Error("La página no dibujó los íconos.");
const cargada = await evaluar(`document.fonts.check("800 100px " + ${JSON.stringify(iconos[0].fuente ?? "")})`);
if (!/bricolage/i.test(iconos[0].fuente ?? "") || !cargada) throw new Error(`La letra no está en Bricolage (${iconos[0].fuente}).`);

mkdirSync(destino, { recursive: true });
for (const { id: nombre, lado, alto, png } of iconos) {
  writeFileSync(resolve(destino, `${nombre}.png`), Buffer.from(png.replace(/^data:image\/png;base64,/, ""), "base64"));
  console.log(`iconos: public/iconos/${nombre}.png (${lado} px, letra al ${Math.round(alto * 100)} % del alto)`);
}
await enviar("Target.closeTarget", { targetId });
ws.close();
