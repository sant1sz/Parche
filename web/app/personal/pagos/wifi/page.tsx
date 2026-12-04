import type { Metadata } from "next";
import { TarjetaWifi } from "./TarjetaWifi";

export const metadata: Metadata = {
  title: "Tarjeta del Wi-Fi",
  robots: { index: false },
};

export default function PaginaTarjetaWifi() {
  return <TarjetaWifi />;
}
