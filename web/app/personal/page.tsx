import type { Metadata } from "next";
import { InicioPersonal } from "./InicioPersonal";

export const metadata: Metadata = {
  title: "Personal",
  robots: { index: false },
};

export default function PaginaPersonal() {
  return <InicioPersonal />;
}
