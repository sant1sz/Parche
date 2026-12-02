import { NextResponse, type NextRequest } from "next/server";

// Revisión rápida antes de mostrar una pantalla del personal: si no hay cookie de sesión, va al
// ingreso. Es solo una comodidad; quien decide si la sesión vale es siempre el backend.
const COOKIE_SESION = "parche_sesion";
const RUTA_INGRESO = "/personal/ingresar";

export function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  if (pathname === RUTA_INGRESO || request.cookies.has(COOKIE_SESION)) {
    return NextResponse.next();
  }
  const ingreso = new URL(RUTA_INGRESO, request.url);
  ingreso.searchParams.set("siguiente", pathname + search);
  return NextResponse.redirect(ingreso);
}

export const config = {
  matcher: ["/personal/:path*"],
};
