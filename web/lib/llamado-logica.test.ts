import assert from "node:assert/strict";
import { test } from "node:test";
import type { LlamadoMesa, MiLlamado } from "./llamado.ts";
import type { MesaPersonal } from "./mesa.ts";
import {
  avisosDe,
  avisosNuevos,
  estadoDelLlamado,
  llamadoActivo,
  llamadosOrdenados,
  minutosEsperando,
  motivoEscrito,
  primerNombre,
  puedeRecordar,
  segundosRestantes,
  textoDeEspera,
  tituloDeMesas,
} from "./llamado-logica.ts";

const T0 = Date.parse("2026-12-04T19:00:00Z");
const iso = (ms: number) => new Date(ms).toISOString();

function llamado(id: number, creadoEn: number, cambios: Partial<LlamadoMesa> = {}): LlamadoMesa {
  return {
    id, idComensal: id, comensal: "Ana", sinConfirmar: false, motivo: null, estado: "PENDIENTE",
    creadoEn: iso(creadoEn), recordadoEn: null, enCaminoPor: null, ...cambios,
  };
}

function mesa(numeroMesa: number, llamados: LlamadoMesa[]): MesaPersonal {
  return { idSesion: numeroMesa * 10, numeroMesa, llamados } as unknown as MesaPersonal;
}

test("el estado del llamado en el pie del comensal", () => {
  const mio = (estado: MiLlamado["estado"]): MiLlamado => ({ estado, motivo: null, creadoEn: iso(T0), segundosParaRecordar: null });
  assert.equal(estadoDelLlamado(null), null);
  assert.equal(estadoDelLlamado(mio("PENDIENTE")), "Llamaste al mesero");
  assert.equal(estadoDelLlamado(mio("EN_CAMINO")), "El mesero viene en camino");
  assert.equal(estadoDelLlamado(mio("ATENDIDO")), "Atendido");
  assert.equal(llamadoActivo(mio("EN_CAMINO")), true);
  assert.equal(llamadoActivo(mio("ATENDIDO")), false);
});

test("recordar: solo sin 'Voy' y pasados los segundos que dijo el servidor, contados desde que llegó la mesa", () => {
  // creadoEn viene del reloj del servidor; aunque el celular vaya 2 minutos adelantado, no cambia nada.
  const pendiente: MiLlamado = { estado: "PENDIENTE", motivo: null, creadoEn: iso(T0 - 120_000), segundosParaRecordar: 180 };
  assert.equal(puedeRecordar(pendiente, T0, T0 + 179_000), false);
  assert.equal(puedeRecordar(pendiente, T0, T0 + 180_000), true);
  assert.equal(puedeRecordar({ ...pendiente, segundosParaRecordar: 0 }, T0, T0), true);
  assert.equal(puedeRecordar({ ...pendiente, estado: "EN_CAMINO", segundosParaRecordar: null }, T0, T0 + 600_000), false);
});

test("los llamados de todas las mesas, del más antiguo al más nuevo", () => {
  const orden = llamadosOrdenados([mesa(6, [llamado(3, T0 + 5_000)]), mesa(2, [llamado(1, T0 + 9_000), llamado(2, T0)])]);
  assert.deepEqual(orden.map((l) => [l.numeroMesa, l.id]), [[2, 2], [6, 3], [2, 1]]);
});

test("un llamado sin 'Voy' se destaca a los 2 minutos", () => {
  assert.equal(minutosEsperando(llamado(1, T0), T0 + 119_000), null);
  assert.equal(minutosEsperando(llamado(1, T0), T0 + 120_000), 2);
  assert.equal(minutosEsperando(llamado(1, T0), T0 + 200_000), 3);
  assert.equal(minutosEsperando(llamado(1, T0, { estado: "EN_CAMINO", enCaminoPor: "Andrés Gómez" }), T0 + 600_000), null);
});

test("suena con cada llamado nuevo y con cada 'Recordar', no al cargar la primera vez", () => {
  const antes = [llamado(1, T0)];
  assert.equal(avisosNuevos(null, antes), 0);
  const conocidos = avisosDe(antes);
  assert.equal(avisosNuevos(conocidos, antes), 0);
  assert.equal(avisosNuevos(conocidos, [...antes, llamado(2, T0 + 1_000)]), 1);
  assert.equal(avisosNuevos(conocidos, [llamado(1, T0, { recordadoEn: iso(T0 + 180_000) })]), 1);
  // "Voy" no suena.
  assert.equal(avisosNuevos(conocidos, [llamado(1, T0, { estado: "EN_CAMINO", enCaminoPor: "Andrés" })]), 0);
});

test("textos: motivo, título de la pestaña y primer nombre", () => {
  assert.equal(motivoEscrito(null), "Llamado");
  assert.equal(motivoEscrito("CUBIERTOS"), "Cubiertos o servilletas");
  assert.equal(tituloDeMesas(0), "Mesas abiertas");
  assert.equal(tituloDeMesas(2), "(2) Llamados · Mesas abiertas");
  assert.equal(primerNombre("Andrés Gómez"), "Andrés");
});

test("cuenta regresiva para volver a llamar después de cancelar", () => {
  const limite = T0 + 30_000;
  assert.equal(segundosRestantes(limite, T0), 30);
  assert.equal(segundosRestantes(limite, T0 + 5_000), 25);
  assert.equal(textoDeEspera(segundosRestantes(limite, T0 + 5_000)), "Podrás llamar de nuevo en 25 s");
  // Con 0,4 s todavía no; al llegar al límite, ya.
  assert.equal(segundosRestantes(limite, T0 + 29_600), 1);
  assert.equal(segundosRestantes(limite, T0 + 30_000), 0);
  assert.equal(segundosRestantes(limite, T0 + 45_000), 0);
});
