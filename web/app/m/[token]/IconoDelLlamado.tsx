import { CircleCheck, Clock, Footprints } from "lucide-react";
import type { EstadoLlamado } from "@/lib/llamado";

/** El ícono que acompaña el estado escrito del llamado: nunca el ícono solo. */
export function IconoDelLlamado({ estado, tamano = 20 }: { estado: EstadoLlamado; tamano?: number }) {
  const Icono = estado === "ATENDIDO" ? CircleCheck : estado === "EN_CAMINO" ? Footprints : Clock;
  return <Icono size={tamano} strokeWidth={2} aria-hidden="true" className="shrink-0" />;
}
