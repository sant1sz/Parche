import type { Metadata } from "next";
import { Suspense } from "react";
import { PedirPorOtro } from "./PedirPorOtro";

export const metadata: Metadata = {
  title: "Pedir",
  robots: { index: false },
};

// "Pedir para…": el mesero pide por una persona de la mesa (modo mesero). Los ids se conocen al pedir
// la página (cacheComponents): se leen dentro de Suspense.
export default function PaginaPedirPorOtro({ params }: PageProps<"/personal/mesas/[idSesion]/pedir/[idComensal]">) {
  return (
    <Suspense fallback={<Cargando />}>
      {params.then(({ idSesion, idComensal }) => (
        <PedirPorOtro idSesion={Number(idSesion)} idComensal={Number(idComensal)} />
      ))}
    </Suspense>
  );
}

function Cargando() {
  return (
    <main className="flex flex-1 items-center justify-center px-5 py-6">
      <p className="text-small text-ink-muted" role="status">
        Cargando…
      </p>
    </main>
  );
}
