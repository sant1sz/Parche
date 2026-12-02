import type { Metadata, Viewport } from "next";
import { Bricolage_Grotesque, Inter } from "next/font/google";
import { temaPorDefecto } from "@/lib/tokens";
import "./globals.css";

// Fuentes del sistema de diseño (docs/diseno). next/font las sirve desde el propio sitio.
const bricolage = Bricolage_Grotesque({
  variable: "--fuente-bricolage",
  subsets: ["latin"],
  display: "swap",
});

const inter = Inter({
  variable: "--fuente-inter",
  subsets: ["latin"],
  display: "swap",
});

export const metadata: Metadata = {
  title: {
    default: "Parche",
    template: "%s | Parche",
  },
  description:
    "Pedido a la mesa por QR, cuenta dividida y cocina en tiempo real para restaurantes y cafeterías de Medellín.",
};

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  viewportFit: "cover",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="es-CO" data-theme={temaPorDefecto} className={`${bricolage.variable} ${inter.variable} h-full`}>
      <body className="flex min-h-full flex-col">{children}</body>
    </html>
  );
}
