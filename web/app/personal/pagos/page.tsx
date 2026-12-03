import type { Metadata } from "next";
import { PagosNegocioPagina } from "./PagosNegocio";

export const metadata: Metadata = {
  title: "Bre-B",
  robots: { index: false },
};

export default function PaginaPagos() {
  return <PagosNegocioPagina />;
}
