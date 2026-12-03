"use client";

// Aviso sonoro de la cocina, generado con Web Audio (sin archivos ni dependencias). Los navegadores
// no dejan sonar nada hasta que la persona toca la pantalla: por eso la cocina empieza con "Empezar
// turno", que llama a activar() dentro de ese toque.

let contexto: AudioContext | null = null;

/**
 * Desbloquea el audio. Debe llamarse dentro de un toque o clic. Devuelve si quedó activo. Sin un gesto
 * del usuario, resume() puede quedar pendiente para siempre: se espera como mucho 1 s.
 */
export async function activarTimbre(): Promise<boolean> {
  try {
    contexto ??= new AudioContext();
    if (contexto.state !== "running") {
      await Promise.race([contexto.resume(), new Promise((listo) => setTimeout(listo, 1000))]);
    }
    return contexto.state === "running";
  } catch {
    return false;
  }
}

/** Dos tonos cortos y claros, que se oyen sobre el ruido de una cocina sin ser molestos. */
export function sonarTimbre(): void {
  if (!contexto || contexto.state !== "running") return;
  const inicio = contexto.currentTime;
  for (const [i, frecuencia] of [880, 1320].entries()) {
    const oscilador = contexto.createOscillator();
    const volumen = contexto.createGain();
    oscilador.type = "sine";
    oscilador.frequency.value = frecuencia;
    const t = inicio + i * 0.18;
    volumen.gain.setValueAtTime(0.0001, t);
    volumen.gain.exponentialRampToValueAtTime(0.4, t + 0.02);
    volumen.gain.exponentialRampToValueAtTime(0.0001, t + 0.16);
    oscilador.connect(volumen).connect(contexto.destination);
    oscilador.start(t);
    oscilador.stop(t + 0.18);
  }
}
