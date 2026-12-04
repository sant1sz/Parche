import { trazoDelQr } from "@/lib/qr";

/**
 * Un código QR de Parche (el Wi-Fi): módulos qr-oscuro sobre qr-claro, con 4 módulos de margen, en los
 * dos temas (docs/diseno, "Códigos QR"). Se dibuja como SVG: nítido en pantalla y al imprimir.
 */
export function CodigoQr({ modulos, etiqueta, className = "" }: { modulos: string[]; etiqueta: string; className?: string }) {
  const { lado, trazo } = trazoDelQr(modulos);
  return (
    <svg
      role="img"
      aria-label={etiqueta}
      viewBox={`0 0 ${lado} ${lado}`}
      shapeRendering="crispEdges"
      className={`block bg-qr-claro ${className}`}
    >
      <rect width={lado} height={lado} className="fill-qr-claro" />
      <path d={trazo} className="fill-qr-oscuro" />
    </svg>
  );
}
