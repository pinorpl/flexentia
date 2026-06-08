/**
 * middleware.ts — Next.js Edge Middleware for JWT-based route protection.
 *
 * Reads the `flexentia_token` cookie (set by auth.ts on login/register).
 *
 * Rules:
 *  - Unauthenticated + protected path  → redirect /login?next=<original>
 *  - Authenticated   + auth path       → redirect /dashboard
 *  - Everything else                   → pass through
 */

import { NextRequest, NextResponse } from "next/server";

const AUTH_PATHS = ["/login", "/register"];

export function middleware(request: NextRequest) {
  const { pathname } = request.nextUrl;
  const token = request.cookies.get("flexentia_token")?.value;

  const isAuthPath = AUTH_PATHS.some((p) => pathname.startsWith(p));

  if (!token && !isAuthPath) {
    const loginUrl = new URL("/login", request.url);
    loginUrl.searchParams.set("next", pathname);
    return NextResponse.redirect(loginUrl);
  }

  if (token && isAuthPath) {
    return NextResponse.redirect(new URL("/dashboard", request.url));
  }

  return NextResponse.next();
}

export const config = {
  // Skip Next.js internals, static files, and favicon
  matcher: ["/((?!_next/static|_next/image|favicon.ico|api).*)"],
};
