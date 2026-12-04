import { pedirApi } from "@/lib/api";
import type { MesaPersonal } from "@/lib/mesa";
import type { MenuComensal } from "@/lib/pedidos";

// Modo mesero: abrir una mesa sin escaneo, agregar a alguien sin celular y pedir por otros.

/**
 * Una mesa del negocio para "Abrir mesa". idSesion: la sesión de una mesa ocupada. pendientesDeAntes: lleva
 * más de 2 horas sin actividad y tiene algo pendiente; se puede tocar para revisarla.
 */
export type MesaDelLocal = { idMesa: number; numero: number; libre: boolean; idSesion: number | null; pendientesDeAntes: boolean };

/** Una línea del pedido que se envía. */
export type LineaParaEnviar = { idProducto: number; cantidad: number; nota: string | null };

export const mesasDelLocal = () => pedirApi<MesaDelLocal[]>("/personal/mesas/todas");

/** Ocupada: 409 MESA_OCUPADA, o PENDIENTES_DE_ANTES si es una mesa para revisar con pendientes. */
export const abrirMesa = (idMesa: number) => pedirApi<MesaPersonal>(`/personal/mesas/${idMesa}/abrir`, { method: "POST" });

export const agregarPersona = (idSesion: number, nombre: string) =>
  pedirApi<MesaPersonal>(`/personal/sesiones/${idSesion}/comensales`, {
    method: "POST",
    body: JSON.stringify({ nombre }),
  });

export const menuDelMesero = () => pedirApi<MenuComensal>("/personal/menu");

/** Con {@link nuevaParte}, lo pedido va a nombre de "Ana (2)": para quien ya pagó su parte. */
export const pedirPor = (idSesion: number, idComensal: number, items: LineaParaEnviar[], nuevaParte: boolean) =>
  pedirApi<MesaPersonal>(`/personal/sesiones/${idSesion}/comensales/${idComensal}/pedidos`, {
    method: "POST",
    body: JSON.stringify({ items, nuevaParte }),
  });
