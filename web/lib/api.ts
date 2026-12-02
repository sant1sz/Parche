// Cliente de la API para el navegador. Las rutas van a /api/*, que la web reenvía al backend, así
// que la cookie de sesión (httpOnly) viaja sola y el JavaScript nunca ve el token.

/** Error con el cuerpo uniforme de la API (RFC 9457). status 0 = no hubo respuesta. */
export class ErrorApi extends Error {
  constructor(
    readonly status: number,
    readonly codigo: string,
    message: string,
    readonly errores: { campo: string; mensaje: string }[] = [],
  ) {
    super(message);
    this.name = "ErrorApi";
  }
}

const SIN_CONEXION = "No pudimos conectar con el servidor. Revisa tu conexión e intenta de nuevo.";
const ERROR_GENERICO = "Algo salió mal. Intenta de nuevo en un momento.";

export async function pedirApi<T>(ruta: string, opciones: RequestInit = {}): Promise<T> {
  let respuesta: Response;
  try {
    respuesta = await fetch(`/api${ruta}`, {
      ...opciones,
      credentials: "same-origin",
      headers: { Accept: "application/json", ...(opciones.body ? { "Content-Type": "application/json" } : {}), ...opciones.headers },
    });
  } catch {
    throw new ErrorApi(0, "SIN_CONEXION", SIN_CONEXION);
  }

  if (respuesta.status === 204) {
    return undefined as T;
  }
  const cuerpo = await respuesta.json().catch(() => null);
  if (!respuesta.ok) {
    throw new ErrorApi(
      respuesta.status,
      cuerpo?.codigo ?? "ERROR",
      cuerpo?.detail ?? ERROR_GENERICO,
      Array.isArray(cuerpo?.errores) ? cuerpo.errores : [],
    );
  }
  return cuerpo as T;
}
