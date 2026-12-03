import assert from "node:assert/strict";
import { test } from "node:test";
import {
  AGRUPAR_MS,
  ConexionEnVivo,
  esperaReintento,
  type Comprobacion,
  type Entorno,
  type EstadoEnVivo,
  type FuenteEventos,
} from "./en-vivo.ts";

// ---------------------------------------------------------------------------------------------
// Dobles de prueba: un EventSource que la prueba controla y un reloj que solo avanza a mano.

class FuenteFalsa implements FuenteEventos {
  readyState = 0;
  onopen: ((evento: Event) => void) | null = null;
  onerror: ((evento: Event) => void) | null = null;
  cerrada = false;
  private manejadores = new Map<string, ((evento: Event) => void)[]>();

  readonly url: string;

  constructor(url: string) {
    this.url = url;
  }

  addEventListener(tipo: string, manejador: (evento: Event) => void) {
    this.manejadores.set(tipo, [...(this.manejadores.get(tipo) ?? []), manejador]);
  }
  close() {
    this.cerrada = true;
    this.readyState = 2;
  }
  // Lo que hace el servidor (o la red):
  abrir() {
    this.readyState = 1;
    this.onopen?.(new Event("open"));
  }
  emitir(tipo: string) {
    for (const m of this.manejadores.get(tipo) ?? []) m(new Event(tipo));
  }
  fallar() {
    this.readyState = 0;
    this.onerror?.(new Event("error"));
  }
}

type CambioPagina = "visible" | "oculta" | "restaurada" | "en-linea";

function escenario({ comprobacion = "seguir" as Comprobacion | (() => Promise<Comprobacion>), visible = true } = {}) {
  const fuentes: FuenteFalsa[] = [];
  const estados: EstadoEnVivo[] = [];
  const llamadas = { alCambio: 0, alConectar: 0, comprobar: 0 };
  let ahora = 0;
  let siguienteId = 1;
  const pendientes = new Map<number, { cuando: number; accion: () => void }>();
  let escuchador: ((cambio: CambioPagina) => void) | null = null;
  const pagina = { visible };

  const entorno: Entorno = {
    crearFuente: (url) => {
      const f = new FuenteFalsa(url);
      fuentes.push(f);
      return f;
    },
    programar: (accion, ms) => {
      const id = siguienteId++;
      pendientes.set(id, { cuando: ahora + ms, accion });
      return id;
    },
    cancelar: (id) => void pendientes.delete(id),
    visible: () => pagina.visible,
    escuchar: (manejador) => {
      escuchador = manejador;
      return () => (escuchador = null);
    },
    aleatorio: () => 0.5,
  };

  const conexion = new ConexionEnVivo(
    {
      url: "/api/comensal/eventos",
      eventos: ["mesa"],
      alCambio: () => llamadas.alCambio++,
      alConectar: () => llamadas.alConectar++,
      comprobar: () => {
        llamadas.comprobar++;
        return typeof comprobacion === "function" ? comprobacion() : Promise.resolve(comprobacion);
      },
      alEstado: (e) => estados.push(e),
    },
    entorno,
  );

  return {
    conexion,
    fuentes,
    estados,
    llamadas,
    ultima: () => fuentes.at(-1)!,
    /** Avanza el reloj y corre lo que venza, en orden. */
    async avanzar(ms: number) {
      const hasta = ahora + ms;
      for (;;) {
        const proxima = [...pendientes.entries()].filter(([, p]) => p.cuando <= hasta).sort((a, b) => a[1].cuando - b[1].cuando)[0];
        if (!proxima) break;
        pendientes.delete(proxima[0]);
        ahora = proxima[1].cuando;
        proxima[1].accion();
        await Promise.resolve();
      }
      ahora = hasta;
    },
    /** Deja correr las promesas pendientes (la comprobación). */
    async promesas() {
      for (let i = 0; i < 5; i++) await Promise.resolve();
    },
    cambiarPagina(cambio: CambioPagina) {
      if (cambio === "oculta") pagina.visible = false;
      if (cambio === "visible" || cambio === "restaurada") pagina.visible = true;
      escuchador?.(cambio);
    },
    proximaEspera: () => Math.min(...[...pendientes.values()].map((p) => p.cuando - ahora)),
    hayPendientes: () => pendientes.size > 0,
  };
}

// ---------------------------------------------------------------------------------------------

test("la espera crece 1, 2, 4… hasta 30 s, con ±20 % al azar", () => {
  assert.deepEqual([0, 1, 2, 3, 4, 5, 6, 10].map((i) => esperaReintento(i, 0.5)), [1000, 2000, 4000, 8000, 16000, 30000, 30000, 30000]);
  assert.equal(esperaReintento(0, 0), 800);
  assert.equal(esperaReintento(0, 1), 1200);
  assert.equal(esperaReintento(10, 1), 36000);
});

test("al abrir recarga el estado completo y queda en vivo", () => {
  const e = escenario();
  e.conexion.iniciar();
  assert.equal(e.ultima().url, "/api/comensal/eventos");
  assert.deepEqual(e.estados, ["conectando"]);
  e.ultima().abrir();
  assert.deepEqual(e.estados, ["conectando", "en-vivo"]);
  assert.equal(e.llamadas.alConectar, 1);
});

test("los avisos seguidos se juntan en una sola recarga", async () => {
  const e = escenario();
  e.conexion.iniciar();
  e.ultima().abrir();
  e.ultima().emitir("mesa");
  e.ultima().emitir("mesa");
  e.ultima().emitir("conectada"); // no es un aviso de cambio
  await e.avanzar(AGRUPAR_MS - 1);
  assert.equal(e.llamadas.alCambio, 0);
  await e.avanzar(1);
  assert.equal(e.llamadas.alCambio, 1);
  e.ultima().emitir("mesa");
  await e.avanzar(AGRUPAR_MS);
  assert.equal(e.llamadas.alCambio, 2);
});

test("con un error de red, consulta el estado y reintenta con espera creciente; al volver, recarga todo", async () => {
  const e = escenario({ comprobacion: "seguir" });
  e.conexion.iniciar();
  e.ultima().abrir();
  const primera = e.ultima();

  primera.fallar();
  assert.equal(primera.cerrada, true, "sin el reintento propio del navegador");
  assert.equal(e.estados.at(-1), "reconectando");
  await e.promesas();
  assert.equal(e.llamadas.comprobar, 1);
  assert.equal(e.proximaEspera(), 1000);

  await e.avanzar(1000);
  assert.equal(e.fuentes.length, 2);
  e.ultima().fallar();
  await e.promesas();
  assert.equal(e.proximaEspera(), 2000);
  await e.avanzar(2000);
  e.ultima().fallar();
  await e.promesas();
  assert.equal(e.proximaEspera(), 4000);

  await e.avanzar(4000);
  e.ultima().abrir();
  assert.equal(e.estados.at(-1), "en-vivo");
  assert.equal(e.llamadas.alConectar, 2, "recarga el estado completo al reconectar");

  // Después de reconectar, la espera vuelve a empezar en 1 s.
  e.ultima().fallar();
  await e.promesas();
  assert.equal(e.proximaEspera(), 1000);
});

test("si la sesión terminó (401 o mesa cerrada), no reintenta más", async () => {
  const e = escenario({ comprobacion: "terminar" });
  e.conexion.iniciar();
  e.ultima().abrir();
  e.ultima().fallar();
  await e.promesas();
  assert.equal(e.estados.at(-1), "terminado");
  assert.equal(e.hayPendientes(), false);
  await e.avanzar(60_000);
  assert.equal(e.fuentes.length, 1);
  e.cambiarPagina("oculta");
  e.cambiarPagina("visible");
  assert.equal(e.fuentes.length, 1, "tampoco al volver a la pestaña");
});

test("el evento \"fin\" se confirma con el GET normal antes de terminar", async () => {
  const e = escenario({ comprobacion: "terminar" });
  e.conexion.iniciar();
  e.ultima().abrir();
  e.ultima().emitir("fin");
  assert.equal(e.ultima().cerrada, true);
  await e.promesas();
  assert.equal(e.llamadas.comprobar, 1);
  assert.equal(e.estados.at(-1), "terminado");
});

test("si la comprobación misma falla (sin red), se trata como error de red", async () => {
  const e = escenario({ comprobacion: () => Promise.reject(new Error("sin red")) });
  e.conexion.iniciar();
  e.ultima().fallar();
  await e.promesas();
  assert.equal(e.estados.at(-1), "reconectando");
  assert.equal(e.proximaEspera(), 1000);
});

test("\"reconectar\" abre otra conexión enseguida, sin espera ni comprobación", () => {
  const e = escenario();
  e.conexion.iniciar();
  e.ultima().abrir();
  e.ultima().emitir("reconectar");
  assert.equal(e.fuentes[0].cerrada, true);
  assert.equal(e.fuentes.length, 2);
  assert.equal(e.llamadas.comprobar, 0);
  e.ultima().abrir();
  assert.equal(e.llamadas.alConectar, 2);
});

test("al ocultar la pestaña cierra la conexión; al volver abre otra de inmediato y recarga", async () => {
  const e = escenario();
  e.conexion.iniciar();
  e.ultima().abrir();
  e.cambiarPagina("oculta");
  assert.equal(e.ultima().cerrada, true);
  assert.equal(e.estados.at(-1), "pausado");
  await e.avanzar(120_000);
  assert.equal(e.fuentes.length, 1, "nada mientras está oculta");

  e.cambiarPagina("visible");
  assert.equal(e.fuentes.length, 2);
  e.ultima().abrir();
  assert.equal(e.estados.at(-1), "en-vivo");
  assert.equal(e.llamadas.alConectar, 2);
});

test("visible con una conexión que parece abierta pero está muerta (Safari): abre otra sin esperar el error", () => {
  const e = escenario();
  e.conexion.iniciar();
  e.ultima().abrir();
  const muerta = e.ultima();
  // Safari la cortó en segundo plano sin avisar: sigue en readyState 1 y no llega "oculta".
  assert.equal(muerta.readyState, 1);
  e.cambiarPagina("visible");
  assert.equal(muerta.cerrada, true);
  assert.equal(e.fuentes.length, 2);
  // El error tardío de la conexión muerta ya no cuenta.
  muerta.fallar();
  assert.equal(e.llamadas.comprobar, 0);
  e.ultima().abrir();
  assert.equal(e.estados.at(-1), "en-vivo");
});

test("al volver del historial (pageshow) también reconecta", () => {
  const e = escenario();
  e.conexion.iniciar();
  e.ultima().abrir();
  e.cambiarPagina("restaurada");
  assert.equal(e.fuentes.length, 2);
});

test("al volver la red, reconecta sin esperar el reintento; si ya estaba en vivo, no hace nada", async () => {
  const e = escenario();
  e.conexion.iniciar();
  e.ultima().fallar();
  await e.promesas();
  assert.equal(e.proximaEspera(), 1000);
  e.cambiarPagina("en-linea");
  assert.equal(e.fuentes.length, 2);
  assert.equal(e.hayPendientes(), false, "el reintento programado se cancela");
  e.ultima().abrir();
  e.cambiarPagina("en-linea");
  assert.equal(e.fuentes.length, 2);
});

test("si se oculta mientras consulta el estado, no programa un reintento", async () => {
  let resolver!: (r: Comprobacion) => void;
  const e = escenario({ comprobacion: () => new Promise((ok) => (resolver = ok)) });
  e.conexion.iniciar();
  e.ultima().fallar();
  e.cambiarPagina("oculta");
  resolver("seguir");
  await e.promesas();
  assert.equal(e.hayPendientes(), false);
  assert.equal(e.estados.at(-1), "pausado");
});

test("empieza en pausa si la pestaña está oculta, y detener corta todo", async () => {
  const e = escenario({ visible: false });
  e.conexion.iniciar();
  assert.equal(e.fuentes.length, 0);
  assert.deepEqual(e.estados, ["pausado"]);
  e.cambiarPagina("visible");
  e.ultima().abrir();
  e.ultima().emitir("mesa");
  e.conexion.detener();
  assert.equal(e.ultima().cerrada, true);
  await e.avanzar(AGRUPAR_MS);
  assert.equal(e.llamadas.alCambio, 0);
  e.cambiarPagina("oculta");
  e.cambiarPagina("visible");
  assert.equal(e.fuentes.length, 1);
});
