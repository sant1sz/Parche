// Service worker de la app del personal de Parche. Se registra con alcance /personal, así que nunca
// controla las pantallas del comensal (/m/...).
//
// Reglas (docs/diseno, "App instalable", y README, "App instalable"):
// - Solo guarda archivos que no cambian: /_next/static/* (llevan un hash en el nombre) y /iconos/.
// - Nunca toca /api/: ni los datos de las mesas, ni el canal en vivo, ni la cuenta. Tampoco guarda las
//   pantallas: siempre se piden a la red. Si no hay red, muestra la página "Sin conexión".
// - Muestra las notificaciones push del personal (docs/diseno, "Notificaciones") y, al tocarlas, abre la
//   pantalla que dicen, solo dentro de /personal.
// - Una versión nueva de este archivo reemplaza a la anterior de una vez (skipWaiting y clients.claim):
//   como no guarda pantallas ni datos, no hay versiones viejas que mezclar.

const ESTATICOS = "parche-estaticos-v1";
const SIN_CONEXION = "parche-sin-conexion-v1";
const RUTA_SIN_CONEXION = "/sin-conexion";
const CACHES_VIGENTES = [ESTATICOS, SIN_CONEXION];

// Límites de lo guardado: lo de más de 30 días o lo que pase de 300 archivos se borra al activar.
const MAXIMA_EDAD_MS = 30 * 24 * 60 * 60 * 1000;
const MAXIMO_DE_ARCHIVOS = 300;
const ENCABEZADO_FECHA = "x-parche-guardado";

/**
 * Qué hacer con una petición.
 * - "pagina": una pantalla del personal. Siempre a la red; sin red, "Sin conexión".
 * - "estatico": un archivo de Next con hash. Primero lo guardado.
 * - "icono": un ícono de la app. Lo guardado y, por detrás, se renueva.
 * - "ninguna": todo lo demás, incluidos /api/ y otros orígenes. El service worker no interviene.
 */
function reglaDe(url, origen, modo) {
  const direccion = new URL(url);
  if (direccion.origin !== origen) return "ninguna";
  const ruta = direccion.pathname;
  if (ruta.startsWith("/api/")) return "ninguna";
  if (modo === "navigate") return ruta === "/personal" || ruta.startsWith("/personal/") ? "pagina" : "ninguna";
  if (ruta.startsWith("/_next/static/")) return "estatico";
  if (ruta.startsWith("/iconos/")) return "icono";
  return "ninguna";
}

/** Los archivos de Next que pide una página: para que "Sin conexión" se vea bien sin red. */
function estaticosDe(html) {
  return [...new Set(html.match(/\/_next\/static\/[^"'\s)\\]+/g) ?? [])];
}

/** Guarda una respuesta con la fecha, para poder purgar por edad. */
async function guardar(nombreCache, peticion, respuesta) {
  if (!respuesta.ok || respuesta.type !== "basic") return;
  const encabezados = new Headers(respuesta.headers);
  encabezados.set(ENCABEZADO_FECHA, String(Date.now()));
  const cuerpo = await respuesta.blob();
  const cache = await caches.open(nombreCache);
  await cache.put(peticion, new Response(cuerpo, { status: respuesta.status, statusText: respuesta.statusText, headers: encabezados }));
}

/**
 * Baja otra vez "Sin conexión" y guarda, en su misma caché, los archivos que usa. Esa caché no se purga
 * por edad: la página y sus estilos van siempre juntos, y lo que ya no usa se borra aquí. La página es
 * obligatoria (sin ella, la instalación falla y se reintenta); un archivo que no baje no la frena.
 */
async function renovarSinConexion() {
  const respuesta = await fetch(RUTA_SIN_CONEXION, { cache: "reload" });
  if (!respuesta.ok) throw new Error(`Sin conexión respondió ${respuesta.status}`);
  const html = await respuesta.clone().text();
  await guardar(SIN_CONEXION, RUTA_SIN_CONEXION, respuesta);
  const usados = estaticosDe(html);
  const cache = await caches.open(SIN_CONEXION);
  await Promise.allSettled(
    usados.map(async (ruta) => {
      if (await cache.match(ruta)) return;
      const guardada = await caches.match(ruta, { cacheName: ESTATICOS });
      await guardar(SIN_CONEXION, ruta, guardada ?? (await fetch(ruta)));
    }),
  );
  const vigentes = new Set([RUTA_SIN_CONEXION, ...usados]);
  for (const peticion of await cache.keys()) {
    if (!vigentes.has(new URL(peticion.url).pathname)) await cache.delete(peticion);
  }
}

/** Borra lo de más de 30 días y, si aún pasan de 300, los más viejos. */
async function purgar() {
  const cache = await caches.open(ESTATICOS);
  const ahora = Date.now();
  const vigentes = [];
  for (const peticion of await cache.keys()) {
    const respuesta = await cache.match(peticion);
    const fecha = Number(respuesta?.headers.get(ENCABEZADO_FECHA) ?? 0);
    if (ahora - fecha > MAXIMA_EDAD_MS) await cache.delete(peticion);
    else vigentes.push({ peticion, fecha });
  }
  vigentes.sort((a, b) => b.fecha - a.fecha);
  await Promise.all(vigentes.slice(MAXIMO_DE_ARCHIVOS).map(({ peticion }) => cache.delete(peticion)));
}

const ICONO_NOTIFICACION = "/iconos/icono-192.png";
const RUTA_INICIO = "/personal";

/** La ruta que abre una notificación: solo pantallas del personal; cualquier otra cosa, el inicio. */
function rutaAbrir(abrir) {
  if (typeof abrir !== "string" || !abrir.startsWith("/")) return RUTA_INICIO;
  const direccion = new URL(abrir, "https://parche.invalid");
  const ruta = direccion.pathname;
  if (direccion.origin !== "https://parche.invalid" || (ruta !== "/personal" && !ruta.startsWith("/personal/"))) return RUTA_INICIO;
  return ruta;
}

/**
 * La notificación para un mensaje del servidor ({titulo, cuerpo, etiqueta, abrir}). Sin cuerpo legible
 * igual se muestra una (el navegador lo exige con userVisibleOnly), genérica.
 */
function notificacionDe(texto) {
  let datos = {};
  try {
    datos = JSON.parse(texto ?? "") ?? {};
  } catch {
    // Mensaje ilegible: la genérica.
  }
  const cadena = (valor) => (typeof valor === "string" && valor.length > 0 ? valor : null);
  const etiqueta = cadena(datos.etiqueta);
  return {
    titulo: cadena(datos.titulo) ?? "Parche",
    opciones: {
      body: cadena(datos.cuerpo) ?? "Tienes un aviso nuevo.",
      icon: ICONO_NOTIFICACION,
      badge: ICONO_NOTIFICACION,
      lang: "es-CO",
      // La misma mesa y el mismo tipo reemplazan a la anterior, y vuelven a sonar.
      ...(etiqueta ? { tag: etiqueta, renotify: true } : {}),
      data: { abrir: rutaAbrir(datos.abrir) },
    },
  };
}

self.addEventListener("install", (evento) => {
  evento.waitUntil(renovarSinConexion().then(() => self.skipWaiting()));
});

self.addEventListener("activate", (evento) => {
  evento.waitUntil(
    (async () => {
      for (const nombre of await caches.keys()) {
        if (!CACHES_VIGENTES.includes(nombre)) await caches.delete(nombre);
      }
      await purgar();
      await self.clients.claim();
    })(),
  );
});

self.addEventListener("message", (evento) => {
  if (evento.data === "renovar-sin-conexion") evento.waitUntil(renovarSinConexion().catch(() => undefined));
});

self.addEventListener("fetch", (evento) => {
  const { request } = evento;
  if (request.method !== "GET") return;
  const regla = reglaDe(request.url, self.location.origin, request.mode);

  if (regla === "pagina") {
    evento.respondWith(
      fetch(request).catch(async () => (await caches.match(RUTA_SIN_CONEXION, { cacheName: SIN_CONEXION })) ?? Response.error()),
    );
  } else if (regla === "estatico") {
    evento.respondWith(
      (async () => {
        // En cualquiera de las dos cachés: los de "Sin conexión" también sirven aquí.
        const guardada = await caches.match(request);
        if (guardada) return guardada;
        const respuesta = await fetch(request);
        evento.waitUntil(guardar(ESTATICOS, request, respuesta.clone()));
        return respuesta;
      })(),
    );
  } else if (regla === "icono") {
    evento.respondWith(
      (async () => {
        const guardada = await caches.match(request, { cacheName: ESTATICOS });
        const deLaRed = fetch(request).then(async (respuesta) => {
          await guardar(ESTATICOS, request, respuesta.clone());
          return respuesta;
        });
        if (guardada) {
          evento.waitUntil(deLaRed.catch(() => undefined));
          return guardada;
        }
        return deLaRed;
      })(),
    );
  }
  // "ninguna": sin respondWith, el navegador la hace como si no hubiera service worker.
});

self.addEventListener("push", (evento) => {
  const { titulo, opciones } = notificacionDe(evento.data?.text());
  evento.waitUntil(self.registration.showNotification(titulo, opciones));
});

self.addEventListener("notificationclick", (evento) => {
  evento.notification.close();
  const ruta = rutaAbrir(evento.notification.data?.abrir);
  evento.waitUntil(
    (async () => {
      // Si la app ya está abierta, se usa esa ventana en vez de abrir otra.
      const abiertas = await self.clients.matchAll({ type: "window", includeUncontrolled: true });
      const delPersonal = abiertas.find((cliente) => {
        const camino = new URL(cliente.url).pathname;
        return camino === "/personal" || camino.startsWith("/personal/");
      });
      if (delPersonal) {
        const enfocada = await delPersonal.focus();
        if (new URL(enfocada.url).pathname !== ruta) await enfocada.navigate(ruta).catch(() => undefined);
        return;
      }
      await self.clients.openWindow(ruta);
    })(),
  );
});

// El navegador cambió la suscripción (venció o la renovó): se suscribe otra vez con la misma clave y se
// le avisa al servidor. Si no se puede, el servidor la borra cuando el servicio de push diga que no existe.
self.addEventListener("pushsubscriptionchange", (evento) => {
  const clave = evento.oldSubscription?.options?.applicationServerKey;
  if (!clave) return;
  evento.waitUntil(
    (async () => {
      const nueva = evento.newSubscription ?? (await self.registration.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: clave }));
      await fetch("/api/personal/push", {
        method: "PUT",
        credentials: "same-origin",
        headers: { "Content-Type": "application/json", Accept: "application/json" },
        body: JSON.stringify(nueva.toJSON()),
      });
    })().catch(() => undefined),
  );
});
