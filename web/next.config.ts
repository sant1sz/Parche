import type { NextConfig } from "next";

// Dirección del backend. Se lee en el servidor de Next, nunca llega al navegador.
// Si el backend no está en localhost:8080, defínela en web/.env.local.
const API_URL = process.env.API_URL ?? "http://localhost:8080";

// Solo en desarrollo: hosts desde los que se puede abrir `npm run dev` además de localhost, por
// ejemplo la IP del computador en la red local para probar desde el celular. Next bloquea por
// defecto los recursos de desarrollo pedidos desde otro host, y la página se queda en "Cargando...".
// Se lee de DEV_ORIGENES (separados por comas) para no dejar IP fijas en el repositorio. Se aceptan
// "192.168.1.3", "http://192.168.1.3:3000" o "*.ejemplo.dev": Next compara solo el nombre del host.
const DEV_ORIGENES = (process.env.DEV_ORIGENES ?? "")
  .split(/[,\s]+/)
  .map((origen) => origen.replace(/^[a-z]+:\/\//i, "").replace(/[:/].*$/, ""))
  .filter(Boolean);

const nextConfig: NextConfig = {
  allowedDevOrigins: DEV_ORIGENES,
  cacheComponents: true,
  partialPrefetching: true,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
  // El service worker se pide siempre al servidor: una versión nueva tiene que llegar en la siguiente
  // visita (README, "App instalable").
  async headers() {
    return [{ source: "/sw.js", headers: [{ key: "Cache-Control", value: "no-cache, max-age=0" }] }];
  },
  // El navegador habla solo con la web: /api/* se reenvía al backend. Así la cookie de sesión es
  // del mismo origen y no hace falta CORS.
  async rewrites() {
    return [{ source: "/api/:path*", destination: `${API_URL}/api/:path*` }];
  },
};

export default nextConfig;
