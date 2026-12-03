// Cliente de la API para el navegador. Las rutas van a /api/*, que la web reenvía al backend, así
// que las cookies de sesión (httpOnly) viajan solas y el JavaScript nunca ve los tokens.
//
// Sin importaciones a propósito: se prueba con el ejecutor de pruebas de Node (lib/api.test.ts).

export const SIN_CONEXION = "No pudimos conectar con el servidor. Intenta de nuevo en un momento.";
const ERROR_GENERICO = "Algo salió mal. Intenta de nuevo en un momento.";

/** Error con el cuerpo uniforme de la API (RFC 9457). status 0 = no hubo respuesta de la API. */
export class ErrorApi extends Error {
  readonly status: number;
  readonly codigo: string;
  readonly errores: { campo: string; mensaje: string }[];
  /** El cuerpo completo del error, con los datos propios de cada caso (por ejemplo, la lista de pendientes al cerrar). */
  readonly datos: Record<string, unknown>;

  constructor(
    status: number,
    codigo: string,
    mensaje: string,
    errores: { campo: string; mensaje: string }[] = [],
    datos: Record<string, unknown> = {},
  ) {
    super(mensaje);
    this.name = "ErrorApi";
    this.status = status;
    this.codigo = codigo;
    this.errores = errores;
    this.datos = datos;
  }
}

/** El cuerpo de error que arma el backend (exception/ManejadorErrores): JSON con status y codigo. */
function esErrorDeLaApi(cuerpo: unknown): cuerpo is { status: number; codigo: string; detail?: string; errores?: unknown } {
  return (
    typeof cuerpo === "object" &&
    cuerpo !== null &&
    typeof (cuerpo as { status?: unknown }).status === "number" &&
    typeof (cuerpo as { codigo?: unknown }).codigo === "string"
  );
}

/**
 * Convierte una respuesta fallida en un {@link ErrorApi}. Si no viene el cuerpo de error de la API
 * (por ejemplo, una página 404 en HTML de Next porque el reenvío a /api no está activo, o un 502 de
 * un proxy), no hubo respuesta del backend: se trata como falta de conexión.
 */
export function errorDeRespuesta(status: number, tipoContenido: string | null, texto: string): ErrorApi {
  let cuerpo: unknown = null;
  if (tipoContenido?.includes("json")) {
    try {
      cuerpo = JSON.parse(texto);
    } catch {
      cuerpo = null;
    }
  }
  if (!esErrorDeLaApi(cuerpo)) {
    return new ErrorApi(0, "SIN_CONEXION", SIN_CONEXION);
  }
  return new ErrorApi(
    status,
    cuerpo.codigo,
    typeof cuerpo.detail === "string" ? cuerpo.detail : ERROR_GENERICO,
    Array.isArray(cuerpo.errores) ? cuerpo.errores : [],
    cuerpo as Record<string, unknown>,
  );
}

export async function pedirApi<T>(ruta: string, opciones: RequestInit = {}): Promise<T> {
  let respuesta: Response;
  try {
    respuesta = await fetch(`/api${ruta}`, {
      ...opciones,
      credentials: "same-origin",
      headers: {
        Accept: "application/json",
        // Con FormData (un archivo), el navegador pone el Content-Type con su separador.
        ...(opciones.body && !(opciones.body instanceof FormData) ? { "Content-Type": "application/json" } : {}),
        ...opciones.headers,
      },
    });
  } catch {
    throw new ErrorApi(0, "SIN_CONEXION", SIN_CONEXION);
  }

  if (respuesta.status === 204) {
    return undefined as T;
  }
  const tipo = respuesta.headers.get("content-type");
  const texto = await respuesta.text().catch(() => "");
  if (!respuesta.ok) {
    throw errorDeRespuesta(respuesta.status, tipo, texto);
  }
  if (!tipo?.includes("json")) {
    // Una respuesta "correcta" que no es JSON no viene de la API (por ejemplo, una página de Next).
    throw new ErrorApi(0, "SIN_CONEXION", SIN_CONEXION);
  }
  try {
    return JSON.parse(texto) as T;
  } catch {
    throw new ErrorApi(0, "SIN_CONEXION", SIN_CONEXION);
  }
}
