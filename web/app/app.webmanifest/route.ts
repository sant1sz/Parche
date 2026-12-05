import { manifest } from "@/lib/instalable";

// El manifest de la app del personal. No es app/manifest.ts a propósito: ese lo enlazaría Next en todas
// las páginas, también en las del comensal, y al comensal no se le invita a instalar nada. Este solo lo
// enlaza app/personal/layout.tsx.
export function GET() {
  return new Response(JSON.stringify(manifest()), {
    headers: { "Content-Type": "application/manifest+json", "Cache-Control": "public, max-age=3600" },
  });
}
