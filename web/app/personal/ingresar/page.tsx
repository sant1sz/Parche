import type { Metadata } from "next";
import { Logotipo } from "@/components/Logotipo";
import { FormularioIngreso } from "./FormularioIngreso";

export const metadata: Metadata = {
  title: "Ingreso del personal",
  robots: { index: false },
};

export default function PaginaIngreso() {
  return (
    <main className="flex flex-1 flex-col px-5 py-6 md:items-center md:justify-center">
      <div className="flex w-full max-w-sm flex-col gap-6">
        <Logotipo />
        <header className="flex flex-col gap-1">
          <h1 className="text-title">Ingreso del personal</h1>
          <p className="text-small text-ink-muted">Para meseros, cocina y dueños del negocio.</p>
        </header>
        <FormularioIngreso />
      </div>
    </main>
  );
}
