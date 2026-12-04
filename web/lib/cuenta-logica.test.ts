import assert from "node:assert/strict";
import { test } from "node:test";
import type { CuentaComensal, ParteCuenta } from "./cuenta.ts";
import type { MesaPersonal } from "./mesa.ts";
import {
  avisoDeMiParte,
  elegidasPendientes,
  pendientesConocidos,
  propinasDeLaMesa,
  resumenDePropinas,
  totalConPropina,
  estadoDeParte,
  leerPesos,
  montoDe,
  partesPendientes,
  propinaMaxima,
  propinaSugerida,
} from "./cuenta-logica.ts";

function parte(id: number, nombre: string, consumo: number, cobertura: ParteCuenta["cobertura"] = null, yo = false): ParteCuenta {
  return { idComensal: id, nombre, orden: id, yo, retirado: false, consumo, lineas: [], cobertura };
}

function cuenta(partes: ParteCuenta[]): CuentaComensal {
  return { estado: "ABIERTA", idYo: 1, demo: true, partes, totalMesa: 0, pagado: 0, porConfirmar: 0, pendiente: 0, breb: null };
}

test("la propina sugerida es el 10 % redondeado a $100, y el tope el 30 % o $10.000", () => {
  assert.equal(propinaSugerida(18_000), 1_800);
  assert.equal(propinaSugerida(25_500), 2_600);
  assert.equal(propinaSugerida(3_500), 400);
  assert.equal(propinaMaxima(18_000), 10_000);
  assert.equal(propinaMaxima(100_000), 30_000);
});

test("partes pendientes y lo que suman las elegidas", () => {
  const c = cuenta([
    parte(1, "Ana", 18_000, null, true),
    parte(2, "Beto", 7_000, { idPago: 9, estado: "AVISADO", metodo: "BREB", idPagador: 2, pagador: "Beto" }),
    parte(3, "Caro", 0),
    parte(4, "Dani", 3_500),
  ]);
  assert.deepEqual(partesPendientes(c).map((p) => p.nombre), ["Ana", "Dani"]);
  assert.equal(montoDe(c, new Set([1, 4])), 21_500);
  // Beto ya está cubierto (otra persona pagó mientras se elegía): no suma ni se envía.
  assert.equal(montoDe(c, new Set([1, 2, 4])), 21_500);
  assert.deepEqual(elegidasPendientes(c, new Set([1, 2, 4])), [1, 4]);
});

test("el estado de cada parte, con quién pagó si fue otra persona", () => {
  assert.equal(estadoDeParte(parte(1, "Ana", 18_000)), "Sin pagar");
  assert.equal(estadoDeParte(parte(3, "Caro", 0)), "Sin consumo");
  assert.equal(
    estadoDeParte(parte(1, "Ana", 18_000, { idPago: 1, estado: "AVISADO", metodo: "BREB", idPagador: 1, pagador: "Ana" })),
    "Pago por confirmar",
  );
  assert.equal(
    estadoDeParte(parte(4, "Caro", 3_500, { idPago: 2, estado: "CONFIRMADO", metodo: "EFECTIVO", idPagador: 2, pagador: "Beto" })),
    "Pagado, pagó Beto",
  );
});

test("el aviso de la propia parte: quién la pagó y si falta confirmar", () => {
  assert.equal(avisoDeMiParte(cuenta([parte(1, "Ana", 18_000, null, true)])), null);
  const porBeto = (estado: "AVISADO" | "CONFIRMADO") =>
    cuenta([parte(1, "Ana", 18_000, { idPago: 3, estado, metodo: "BREB", idPagador: 2, pagador: "Beto" }, true)]);
  assert.equal(avisoDeMiParte(porBeto("CONFIRMADO")), "Beto pagó tu parte.");
  assert.equal(avisoDeMiParte(porBeto("AVISADO")), "Beto pagó tu parte. Falta que el mesero lo confirme.");
  const propia = cuenta([parte(1, "Ana", 18_000, { idPago: 3, estado: "CONFIRMADO", metodo: "BREB", idPagador: 1, pagador: "Ana" }, true)]);
  assert.equal(avisoDeMiParte(propia), "Pagaste tu parte.");
});

test("Otro valor: pesos enteros, se aceptan puntos y el signo", () => {
  assert.equal(leerPesos("2500"), 2_500);
  assert.equal(leerPesos("$2.500"), 2_500);
  assert.equal(leerPesos("0"), 0);
  assert.equal(leerPesos("2,5"), null);
  assert.equal(leerPesos("-100"), null);
  assert.equal(leerPesos(""), null);
});

function mesa(cuenta: Partial<MesaPersonal["cuenta"]>, pedidos = 0): MesaPersonal {
  return {
    idSesion: 1, numeroMesa: 6, estado: "ABIERTA", abiertaEn: "", ultimaActividadEn: "", revisar: false, porConfirmar: 0,
    pedidosPorConfirmar: 0, comensales: [], llamados: [],
    pedidos: Array.from({ length: pedidos }, (_, i) => ({ id: i, estado: "RECIBIDO" as const, idComensal: 1, comensal: "Ana", lineas: [] })),
    cuenta: { total: 0, pagado: 0, porConfirmar: 0, pendiente: 0, pagada: false, partes: [], pagos: [], rechazados: [], ...cuenta },
  };
}
const pago = (estado: "AVISADO" | "CONFIRMADO", monto: number, propina: number) =>
  ({ id: 1, estado, metodo: "BREB" as const, pagador: "Ana", cubre: ["Ana"], monto, propina, avisadoEn: null });

test("lo que recibió el mesero, con la propina aparte", () => {
  assert.equal(sinEspacios(totalConPropina(25_000, 2_500)), "$27.500,incluye$2.500depropina");
  assert.equal(sinEspacios(totalConPropina(25_000, 0)), "$25.000");
});

test("propinas de la mesa: confirmadas y por confirmar", () => {
  assert.deepEqual(propinasDeLaMesa(mesa({ pagos: [pago("CONFIRMADO", 18_000, 1_800), pago("AVISADO", 7_000, 700)] })), {
    confirmadas: 1_800,
    porConfirmar: 700,
  });
  assert.equal(resumenDePropinas({ confirmadas: 0, porConfirmar: 0 }), null);
  assert.equal(sinEspacios(resumenDePropinas({ confirmadas: 1_800, porConfirmar: 700 }) ?? ""), "Propinas$1.800,más$700porconfirmar.");
  assert.equal(sinEspacios(resumenDePropinas({ confirmadas: 1_800, porConfirmar: 0 }) ?? ""), "Propinas$1.800.");
  assert.equal(sinEspacios(resumenDePropinas({ confirmadas: 0, porConfirmar: 700 }) ?? ""), "Propinasporconfirmar$700.");
});

test("los pendientes para cerrar que la vista ya conoce", () => {
  assert.equal(pendientesConocidos(mesa({})), null);
  const conTodo = mesa(
    {
      partes: [
        { idComensal: 1, nombre: "Ana", retirado: false, consumo: 18_000, estado: "PAGADO" },
        { idComensal: 2, nombre: "Beto", retirado: false, consumo: 7_000, estado: "SIN_PAGAR" },
      ],
      pagos: [pago("AVISADO", 18_000, 0)],
    },
    2,
  );
  assert.deepEqual(pendientesConocidos(conTodo), { sinPagar: [{ nombre: "Beto", monto: 7_000 }], pagosPorConfirmar: 1, pedidosSinEntregar: 2 });
});

function sinEspacios(texto: string) {
  return texto.replace(/\s/g, "");
}
