import type { LineaParaEnviar } from "./mesero.ts";
import type { MenuComensal, ProductoMenu } from "./pedidos.ts";

// Lógica del pedido que arma el mesero ("Pedir para…"), sin React: se prueba con node --test.

/** Hasta 50 de un mismo producto, como en el carrito del cliente (ItemCarritoRequest). */
export const MAXIMO_POR_PRODUCTO = 50;

/** Lo que va eligiendo el mesero, por producto: una línea por producto, con su nota. */
export type Armado = Record<number, { cantidad: number; nota: string | null }>;

export type LineaArmada = { producto: ProductoMenu; cantidad: number; nota: string | null; subtotal: number };

function sin(armado: Armado, idProducto: number): Armado {
  return Object.fromEntries(Object.entries(armado).filter(([id]) => Number(id) !== idProducto));
}

/** Suma (o resta, con delta negativo) a un producto. En 0 sale del pedido; nunca pasa del máximo. */
export function sumar(armado: Armado, idProducto: number, delta: number): Armado {
  const actual = armado[idProducto];
  const cantidad = Math.min(MAXIMO_POR_PRODUCTO, Math.max(0, (actual?.cantidad ?? 0) + delta));
  const resto = sin(armado, idProducto);
  return cantidad === 0 ? resto : { ...resto, [idProducto]: { cantidad, nota: actual?.nota ?? null } };
}

/** La nota del producto, sin espacios de sobra; vacía es sin nota. Solo para lo que ya está en el pedido. */
export function conNota(armado: Armado, idProducto: number, nota: string): Armado {
  const actual = armado[idProducto];
  if (!actual) return armado;
  const limpia = nota.trim().replace(/\s+/g, " ");
  return { ...armado, [idProducto]: { ...actual, nota: limpia === "" ? null : limpia } };
}

/** Desde la hoja del producto: la cantidad y la nota juntas. Con cantidad 0, el producto sale del pedido. */
export function fijar(armado: Armado, idProducto: number, cantidad: number, nota: string): Armado {
  const limitada = Math.min(MAXIMO_POR_PRODUCTO, Math.max(0, Math.trunc(cantidad)));
  const resto = sin(armado, idProducto);
  return limitada === 0 ? resto : conNota({ ...resto, [idProducto]: { cantidad: limitada, nota: null } }, idProducto, nota);
}

/** Las líneas del pedido en el orden del menú, con el precio de ahora. Lo que ya no está en el menú no aparece. */
export function lineasDelArmado(armado: Armado, menu: MenuComensal): LineaArmada[] {
  return menu.categorias
    .flatMap((c) => c.productos)
    .filter((p) => armado[p.id] !== undefined)
    .map((p) => ({ producto: p, cantidad: armado[p.id].cantidad, nota: armado[p.id].nota, subtotal: p.precio * armado[p.id].cantidad }));
}

export const totalDe = (lineas: LineaArmada[]) => lineas.reduce((suma, l) => suma + l.subtotal, 0);

export const cantidadDe = (lineas: LineaArmada[]) => lineas.reduce((suma, l) => suma + l.cantidad, 0);

/** "1 producto", "3 productos": cuántas unidades lleva el pedido. */
export function textoDeCantidad(cantidad: number): string {
  return cantidad === 1 ? "1 producto" : `${cantidad} productos`;
}

/** Los productos del pedido que se agotaron mientras el mesero lo armaba: hay que quitarlos para enviar. */
export function agotadosDe(lineas: LineaArmada[]): string[] {
  return lineas.filter((l) => !l.producto.disponible).map((l) => l.producto.nombre);
}

export function paraEnviar(lineas: LineaArmada[]): LineaParaEnviar[] {
  return lineas.map((l) => ({ idProducto: l.producto.id, cantidad: l.cantidad, nota: l.nota }));
}

/**
 * El nombre de la parte aparte, igual que en el servidor (MeseroService.nombreDeNuevaParte): "Ana" pasa a
 * "Ana (2)"; si ya existe, "Ana (3)". De "Ana (2)" también sale "Ana (3)". Cabe en 40 caracteres.
 */
export function nombreDeNuevaParte(nombre: string, enLaMesa: string[]): string {
  for (let numero = 2; ; numero++) {
    const candidata = conNumero(nombre, numero);
    if (!enLaMesa.includes(candidata)) return candidata;
  }
}

/** ¿"Ana (2)" es una parte aparte de "Ana" (o de "Ana (3)")? Igual que en el servidor (MeseroService.esParteDe). */
export function esParteDe(candidata: string, nombre: string): boolean {
  const sufijo = candidata.match(/ \((\d{1,3})\)$/);
  if (!sufijo) return false;
  const numero = Number(sufijo[1]);
  return numero >= 2 && candidata === conNumero(nombre, numero);
}

function conNumero(nombre: string, numero: number): string {
  const base = nombre.replace(/ \(\d+\)$/, "");
  const sufijo = ` (${numero})`;
  return (base.length + sufijo.length > 40 ? base.slice(0, 40 - sufijo.length).trim() : base) + sufijo;
}

type PersonaParaParte = { nombre: string; sinCelular: boolean; parte: "SIN_PAGAR" | "POR_CONFIRMAR" | "PAGADO" | null };

/**
 * A nombre de quién va lo que el mesero pide para alguien cuya parte ya tiene un pago, igual que en el
 * servidor: su parte aparte que sigue sin pagar, si la hay; si no, una nueva. `nombresVistos`: quienes
 * están en la mesa y las partes de la cuenta (también las de quien ya se fue).
 */
export function parteAparteDe(nombre: string, enLaMesa: PersonaParaParte[], nombresVistos: string[]): string {
  const abierta = enLaMesa.find((p) => p.sinCelular && p.parte !== "POR_CONFIRMAR" && p.parte !== "PAGADO" && esParteDe(p.nombre, nombre));
  return abierta ? abierta.nombre : nombreDeNuevaParte(nombre, nombresVistos);
}
