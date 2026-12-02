import type { NextConfig } from "next";

// Dirección del backend. Se lee en el servidor de Next, nunca llega al navegador.
// Si el backend no está en localhost:8080, defínela en web/.env.local.
const API_URL = process.env.API_URL ?? "http://localhost:8080";

const nextConfig: NextConfig = {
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
  // El navegador habla solo con la web: /api/* se reenvía al backend. Así la cookie de sesión es
  // del mismo origen y no hace falta CORS.
  async rewrites() {
    return [{ source: "/api/:path*", destination: `${API_URL}/api/:path*` }];
  },
};

export default nextConfig;
