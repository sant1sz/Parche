import { ErrorApi, SIN_CONEXION } from "./api.ts";

export const MESA_NO_ENCONTRADA = "No encontramos esta mesa. Pide ayuda al personal del lugar.";

/**
 * Mensaje para cuando no se puede abrir la mesa del QR. Un token con formato inválido (400) y uno
 * que no existe (404) son lo mismo para el cliente: "no encontramos esta mesa". Sin conexión, se
 * dice eso; cualquier otro error, con el mensaje de la API.
 */
export function mensajeMesaNoDisponible(error: unknown): string {
  if (!(error instanceof ErrorApi)) {
    return SIN_CONEXION;
  }
  if (error.status === 400 || error.status === 404) {
    return MESA_NO_ENCONTRADA;
  }
  return error.message;
}
