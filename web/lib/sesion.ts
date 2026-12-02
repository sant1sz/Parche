import { pedirApi } from "@/lib/api";
import type { Tema } from "@/lib/tokens";

export type Rol = "DUENO" | "MESERO" | "COCINA";

export type UsuarioSesion = {
  id: number;
  nombre: string;
  correo: string;
  rol: Rol;
  negocio: {
    id: number;
    nombre: string;
    barrio: string | null;
    ciudad: string;
    demo: boolean;
    tema: Tema;
  };
};

export const NOMBRE_DEL_ROL: Record<Rol, string> = {
  DUENO: "Dueño",
  MESERO: "Mesero",
  COCINA: "Cocina",
};

export const RUTA_INGRESO = "/personal/ingresar";
export const RUTA_INICIO = "/personal";

export function ingresar(correo: string, contrasena: string) {
  return pedirApi<UsuarioSesion>("/auth/ingresar", {
    method: "POST",
    body: JSON.stringify({ correo, contrasena }),
  });
}

export function usuarioActual() {
  return pedirApi<UsuarioSesion>("/auth/yo");
}

export function salir() {
  return pedirApi<void>("/auth/salir", { method: "POST" });
}

/** Solo rutas del personal dentro del sitio: evita que ?siguiente= mande a otro dominio. */
export function destinoSeguro(siguiente: string | null): string {
  if (siguiente && siguiente.startsWith(RUTA_INICIO) && !siguiente.startsWith("//")) {
    return siguiente;
  }
  return RUTA_INICIO;
}
