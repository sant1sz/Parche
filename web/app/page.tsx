import { Logotipo } from "@/components/Logotipo";

// Página inicial provisional. El menú del cliente se abre desde el QR de cada mesa.
export default function Home() {
  return (
    <main className="flex flex-1 flex-col items-start justify-center gap-4 px-5 py-6">
      <Logotipo tamano="display" />
      <p className="max-w-sm text-body text-ink-muted">
        Pedido a la mesa para restaurantes y cafeterías de Medellín. Cada quien pide desde su celular y paga su
        parte.
      </p>
    </main>
  );
}
