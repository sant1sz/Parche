import type { Metadata, Viewport } from "next";
import { COLOR_DEL_TEMA, RUTA_MANIFEST } from "@/lib/instalable";
import { SCRIPT_AVISO_TEMPRANO } from "@/lib/instalacion";
import { RegistrarApp } from "./RegistrarApp";

// Las pantallas del personal son la app instalable (docs/diseno, "App instalable"): solo aquí se enlaza el
// manifest y se registra el service worker. Las del comensal (/m/...) no tienen nada de esto.
export const metadata: Metadata = {
  manifest: RUTA_MANIFEST,
  appleWebApp: { capable: true, title: "Parche", statusBarStyle: "black" },
  icons: { apple: "/iconos/apple-touch-icon.png" },
};

export const viewport: Viewport = {
  themeColor: COLOR_DEL_TEMA,
};

export default function LayoutPersonal({ children }: LayoutProps<"/personal">) {
  return (
    <>
      {/* Antes que React: el aviso de instalación puede llegar antes de la hidratación (lib/instalacion.ts). */}
      <script dangerouslySetInnerHTML={{ __html: SCRIPT_AVISO_TEMPRANO }} />
      {children}
      <RegistrarApp />
    </>
  );
}
