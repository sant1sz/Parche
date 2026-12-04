import assert from "node:assert/strict";
import { test } from "node:test";
import type { MenuComensal } from "./pedidos.ts";
import {
  MAXIMO_POR_PRODUCTO,
  agotadosDe,
  cantidadDe,
  conNota,
  esParteDe,
  fijar,
  lineasDelArmado,
  nombreDeNuevaParte,
  paraEnviar,
  parteAparteDe,
  sumar,
  textoDeCantidad,
  totalDe,
  type Armado,
} from "./mesero-logica.ts";

const MENU: MenuComensal = {
  categorias: [
    {
      id: 1,
      nombre: "Desayunos",
      productos: [
        { id: 10, nombre: "Calentado paisa", descripcion: null, precio: 18_000, disponible: true },
        { id: 11, nombre: "Tamal antioqueño", descripcion: null, precio: 16_000, disponible: false },
      ],
    },
    { id: 2, nombre: "Bebidas", productos: [{ id: 20, nombre: "Tinto", descripcion: null, precio: 3_500, disponible: true }] },
  ],
};

test("sumar y restar: en 0 sale del pedido y nunca pasa de 50", () => {
  let armado: Armado = {};
  armado = sumar(armado, 20, 1);
  armado = sumar(armado, 20, 1);
  assert.deepEqual(armado, { 20: { cantidad: 2, nota: null } });
  armado = sumar(armado, 20, -1);
  assert.equal(armado[20].cantidad, 1);
  armado = sumar(armado, 20, -1);
  assert.deepEqual(armado, {});
  assert.deepEqual(sumar({}, 20, -1), {});
  assert.equal(sumar({ 20: { cantidad: MAXIMO_POR_PRODUCTO, nota: null } }, 20, 1)[20].cantidad, MAXIMO_POR_PRODUCTO);
});

test("la nota se limpia, vacía es sin nota, y se conserva al sumar", () => {
  let armado = sumar({}, 20, 1);
  armado = conNota(armado, 20, "  sin   azúcar ");
  assert.equal(armado[20].nota, "sin azúcar");
  armado = sumar(armado, 20, 1);
  assert.deepEqual(armado[20], { cantidad: 2, nota: "sin azúcar" });
  assert.equal(conNota(armado, 20, "   ")[20].nota, null);
  assert.deepEqual(conNota({}, 20, "algo"), {}, "solo a lo que ya está en el pedido");
});

test("fijar cantidad y nota desde la hoja del producto; en 0 sale del pedido", () => {
  assert.deepEqual(fijar({}, 20, 2, " sin azúcar "), { 20: { cantidad: 2, nota: "sin azúcar" } });
  assert.deepEqual(fijar({ 20: { cantidad: 2, nota: "x" } }, 20, 0, "x"), {});
  assert.equal(fijar({}, 20, 99, "")[20].cantidad, MAXIMO_POR_PRODUCTO);
});

test("las líneas van en el orden del menú, con subtotal, total y cuántos productos", () => {
  const armado: Armado = { 20: { cantidad: 2, nota: "sin azúcar" }, 10: { cantidad: 1, nota: null } };
  const lineas = lineasDelArmado(armado, MENU);
  assert.deepEqual(lineas.map((l) => [l.producto.nombre, l.cantidad, l.subtotal]), [
    ["Calentado paisa", 1, 18_000],
    ["Tinto", 2, 7_000],
  ]);
  assert.equal(totalDe(lineas), 25_000);
  assert.equal(cantidadDe(lineas), 3);
  assert.equal(textoDeCantidad(3), "3 productos");
  assert.equal(textoDeCantidad(1), "1 producto");
  assert.deepEqual(paraEnviar(lineas), [
    { idProducto: 10, cantidad: 1, nota: null },
    { idProducto: 20, cantidad: 2, nota: "sin azúcar" },
  ]);
});

test("un producto que se agotó mientras se armaba el pedido se señala", () => {
  const lineas = lineasDelArmado({ 11: { cantidad: 1, nota: null }, 20: { cantidad: 1, nota: null } }, MENU);
  assert.deepEqual(agotadosDe(lineas), ["Tamal antioqueño"]);
});

test("el nombre de la parte aparte, igual que en el servidor", () => {
  assert.equal(nombreDeNuevaParte("Ana", ["Ana"]), "Ana (2)");
  assert.equal(nombreDeNuevaParte("Ana", ["Ana", "Ana (2)"]), "Ana (3)");
  assert.equal(nombreDeNuevaParte("Ana (2)", ["Ana", "Ana (2)"]), "Ana (3)");
  const largo = "María Fernanda de los Ángeles Restrepo O";
  const parte = nombreDeNuevaParte(largo, [largo]);
  assert.ok(parte.length <= 40 && parte.endsWith(" (2)"));
});

test("las partes apartes de Ana, igual que en el servidor", () => {
  assert.equal(esParteDe("Ana (2)", "Ana"), true);
  assert.equal(esParteDe("Ana (3)", "Ana (2)"), true);
  assert.equal(esParteDe("Ana", "Ana"), false);
  assert.equal(esParteDe("Ana (1)", "Ana"), false);
  assert.equal(esParteDe("Anita (2)", "Ana"), false);
});

test("lo nuevo suma a la parte aparte sin pagar; si ya se pagó, abre la siguiente", () => {
  const ana = { nombre: "Ana", sinCelular: false, parte: "PAGADO" as const };
  const ana2 = (parte: "SIN_PAGAR" | "POR_CONFIRMAR" | "PAGADO" | null) => ({ nombre: "Ana (2)", sinCelular: true, parte });
  assert.equal(parteAparteDe("Ana", [ana], ["Ana"]), "Ana (2)");
  assert.equal(parteAparteDe("Ana", [ana, ana2("SIN_PAGAR")], ["Ana", "Ana (2)"]), "Ana (2)");
  assert.equal(parteAparteDe("Ana", [ana, ana2(null)], ["Ana", "Ana (2)"]), "Ana (2)");
  assert.equal(parteAparteDe("Ana", [ana, ana2("POR_CONFIRMAR")], ["Ana", "Ana (2)"]), "Ana (3)");
  assert.equal(parteAparteDe("Ana (2)", [ana, ana2("PAGADO")], ["Ana", "Ana (2)"]), "Ana (3)");
  // Alguien que escaneó y se llama "Ana (2)" no es una parte aparte.
  assert.equal(parteAparteDe("Ana", [ana, { ...ana2("SIN_PAGAR"), sinCelular: false }], ["Ana", "Ana (2)"]), "Ana (3)");
  // "Ana (2)" ya no está, pero su parte sigue en la cuenta: el nombre no se repite.
  assert.equal(parteAparteDe("Ana", [ana], ["Ana", "Ana (2)"]), "Ana (3)");
});
