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
  // Pantalla completa en el iPhone: los márgenes del área segura los pone globals.css (body y pb-segura).
  viewportFit: "cover",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="es-CO" data-theme={temaPorDefecto} className={`${bricolage.variable} ${inter.variable} h-full`}>
      {/* suppressHydrationWarning solo ignora atributos del propio <body>: algunas extensiones del
          navegador (por ejemplo, ColorZilla con cz-shortcut-listen) los agregan antes de que React hidrate. */}
      <body className="flex min-h-full flex-col" suppressHydrationWarning>
        {children}
      </body>
    </html>
  );
}
