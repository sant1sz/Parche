import type { Metadata } from "next";
import { PantallaCocina } from "./PantallaCocina";

export const metadata: Metadata = {
  title: "Cocina",
  robots: { index: false },
};

export default function PaginaCocina() {
  return <PantallaCocina />;
}
