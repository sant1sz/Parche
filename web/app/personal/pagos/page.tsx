import type { Metadata } from "next";
import { PagosNegocioPagina } from "./PagosNegocio";

export const metadata: Metadata = {
  title: "Pagos y Wi-Fi",
  robots: { index: false },
};

export default function PaginaPagos() {
  return <PagosNegocioPagina />;
}
