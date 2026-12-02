import type { Metadata } from "next";
import { MesasAbiertas } from "./MesasAbiertas";

export const metadata: Metadata = {
  title: "Mesas",
  robots: { index: false },
};

export default function PaginaMesas() {
  return <MesasAbiertas />;
}
