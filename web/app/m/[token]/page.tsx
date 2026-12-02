import type { Metadata } from "next";
import { Suspense } from "react";
import { EntradaMesa } from "./EntradaMesa";

export const metadata: Metadata = {
  title: "Tu mesa",
  robots: { index: false },
};

// Lo que abre el QR o la etiqueta NFC de una mesa. El token se conoce al pedir la página
// (cacheComponents): se lee dentro de Suspense.
export default function PaginaMesa({ params }: PageProps<"/m/[token]">) {
  return (
    <Suspense fallback={<Cargando />}>
      {params.then(({ token }) => (
        <EntradaMesa token={token} />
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
