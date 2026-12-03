// Conexión de tiempo real (Server-Sent Events) con el backend: la mesa y el mesero ven los cambios al
// instante. Los eventos solo avisan que algo cambió; quien los recibe vuelve a pedir el estado con los
// GET de siempre. Sin importaciones: se prueba con node --test (lib/en-vivo.test.ts), con un
// EventSource falso y temporizadores controlados.
//
// Reglas:
// - Al abrir (y al reabrir) se recarga el estado completo: lo que pasó mientras no había conexión no se
//   pierde.
// - EventSource no dice el código HTTP de un error. Ante cualquier error se cierra (sin el reintento
//   propio del navegador) y se consulta el estado con el GET normal: si la sesión terminó (401, mesa
//   cerrada), quien llama muestra su pantalla y no se reintenta más. Si no, se reintenta con espera
//   creciente; mientras tanto la pantalla sigue con su actualización periódica.
// - Safari corta la conexión con la pestaña en segundo plano y al volver la sigue mostrando abierta
//   (readyState 1) hasta que falla. Por eso al ocultarse se cierra, y al volver se abre una nueva de
//   inmediato, aunque la vieja parezca abierta.

export type EstadoEnVivo = "conectando" | "en-vivo" | "reconectando" | "pausado" | "terminado";

/** Resultado de consultar el estado con el GET normal después de un error. */
export type Comprobacion = "seguir" | "terminar";

/** Lo que se usa de EventSource. */
export interface FuenteEventos {
  readonly readyState: number;
  onopen: ((evento: Event) => void) | null;
  onerror: ((evento: Event) => void) | null;
  addEventListener(tipo: string, manejador: (evento: Event) => void): void;
  close(): void;
}

/** Lo que se usa del navegador; en las pruebas, una versión falsa. */
export type Entorno = {
  crearFuente(url: string): FuenteEventos;
  programar(accion: () => void, ms: number): number;
  cancelar(id: number): void;
  visible(): boolean;
  /** "visible", "oculta" (visibilitychange), "restaurada" (pageshow desde el historial) o "en-linea". */
  escuchar(manejador: (cambio: "visible" | "oculta" | "restaurada" | "en-linea") => void): () => void;
  /** Entre 0 y 1. */
  aleatorio(): number;
};

export type OpcionesEnVivo = {
  url: string;
  /** Eventos que significan "algo cambió" (por ejemplo, "mesa" o "mesas"). */
  eventos: string[];
  /** Algo cambió: recargar. Los avisos seguidos se juntan en una sola llamada. */
  alCambio(): void;
  /** Se abrió la conexión: recargar el estado completo. */
  alConectar(): void;
  /**
   * Hubo un error o la conexión terminó: consultar el estado con el GET normal. Devuelve "terminar" si
   * la sesión terminó (quien llama ya mostró su pantalla) y "seguir" si fue un problema de red o del
   * servidor.
   */
  comprobar(): Promise<Comprobacion>;
  alEstado(estado: EstadoEnVivo): void;
};

/** Cuánto juntar avisos seguidos antes de recargar. */
export const AGRUPAR_MS = 150;
const ESPERA_MAXIMA_MS = 30_000;

/** Espera antes del reintento número `intento` (0, 1, 2…): 1, 2, 4… hasta 30 s, ±20 % al azar. */
export function esperaReintento(intento: number, aleatorio: number): number {
  const base = Math.min(ESPERA_MAXIMA_MS, 1000 * 2 ** Math.max(0, intento));
  return Math.round(base * (0.8 + 0.4 * Math.min(1, Math.max(0, aleatorio))));
}

export class ConexionEnVivo {
  private fuente: FuenteEventos | null = null;
  private reintento: number | null = null;
  private agrupando: number | null = null;
  private intentos = 0;
  private estado: EstadoEnVivo | null = null;
  private dejarDeEscuchar: (() => void) | null = null;
  private detenida = false;
  /** Cada conexión abierta tiene su número: lo que llega de una vieja se ignora. */
  private generacion = 0;

  private readonly opciones: OpcionesEnVivo;
  private readonly entorno: Entorno;

  constructor(opciones: OpcionesEnVivo, entorno: Entorno) {
    this.opciones = opciones;
    this.entorno = entorno;
  }

  iniciar(): void {
    this.dejarDeEscuchar = this.entorno.escuchar((cambio) => this.alCambiarPagina(cambio));
    if (this.entorno.visible()) this.abrir();
    else this.cambiarEstado("pausado");
  }

  detener(): void {
    this.detenida = true;
    this.dejarDeEscuchar?.();
    this.dejarDeEscuchar = null;
    this.cerrarFuente();
    this.cancelarReintento();
    if (this.agrupando !== null) this.entorno.cancelar(this.agrupando);
    this.agrupando = null;
  }

  private alCambiarPagina(cambio: "visible" | "oculta" | "restaurada" | "en-linea"): void {
    if (this.detenida || this.estado === "terminado") return;
    if (cambio === "oculta") {
      // Safari la cortaría igual; cerrada, no gasta batería ni cuenta como conexión abierta.
      this.cerrarFuente();
      this.cancelarReintento();
      // Una comprobación en curso ya no debe programar un reintento con la pestaña oculta.
      this.generacion++;
      this.cambiarEstado("pausado");
      return;
    }
    if (cambio === "en-linea" && this.estado === "en-vivo") return;
    if (!this.entorno.visible()) return;
    // Volvió la pestaña (o la red): una conexión nueva ya, aunque la vieja parezca abierta.
    this.intentos = 0;
    this.abrir();
  }

  private abrir(): void {
    this.cerrarFuente();
    this.cancelarReintento();
    if (this.estado !== "reconectando") this.cambiarEstado("conectando");
    const generacion = ++this.generacion;
    const fuente = this.entorno.crearFuente(this.opciones.url);
    this.fuente = fuente;
    const vigente = () => !this.detenida && generacion === this.generacion;
    fuente.onopen = () => {
      if (!vigente()) return;
      this.intentos = 0;
      this.cambiarEstado("en-vivo");
      this.opciones.alConectar();
    };
    fuente.onerror = () => {
      if (vigente()) this.fallar();
    };
    for (const evento of this.opciones.eventos) {
      fuente.addEventListener(evento, () => {
        if (vigente()) this.avisarCambio();
      });
    }
    // El servidor la cierra a propósito (por ejemplo, para renovar la sesión del personal): otra ya.
    fuente.addEventListener("reconectar", () => {
      if (!vigente()) return;
      this.intentos = 0;
      this.abrir();
    });
    // El lugar o la sesión terminó: se confirma con el GET normal antes de mostrar nada.
    fuente.addEventListener("fin", () => {
      if (vigente()) this.fallar();
    });
  }

  private fallar(): void {
    this.cerrarFuente();
    this.cambiarEstado("reconectando");
    const generacion = this.generacion;
    const seguir = (resultado: Comprobacion) => {
      if (this.detenida || generacion !== this.generacion) return;
      if (resultado === "terminar") {
        this.cambiarEstado("terminado");
        this.detener();
        return;
      }
      const espera = esperaReintento(this.intentos++, this.entorno.aleatorio());
      this.reintento = this.entorno.programar(() => {
        this.reintento = null;
        this.abrir();
      }, espera);
    };
    this.opciones.comprobar().then(seguir, () => seguir("seguir"));
  }

  private avisarCambio(): void {
    if (this.agrupando !== null) return;
    this.agrupando = this.entorno.programar(() => {
      this.agrupando = null;
      if (!this.detenida) this.opciones.alCambio();
    }, AGRUPAR_MS);
  }

  private cerrarFuente(): void {
    if (!this.fuente) return;
    this.fuente.onopen = null;
    this.fuente.onerror = null;
    this.fuente.close();
    this.fuente = null;
    // Lo que llegue tarde de la fuente vieja no cuenta.
    this.generacion++;
  }

  private cancelarReintento(): void {
    if (this.reintento !== null) this.entorno.cancelar(this.reintento);
    this.reintento = null;
  }

  private cambiarEstado(estado: EstadoEnVivo): void {
    if (estado === this.estado) return;
    this.estado = estado;
    this.opciones.alEstado(estado);
  }
}
