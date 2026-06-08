/**
 * auth.ts — token management helpers (client-side only).
 *
 * Strategy:
 *  - JWT stored in localStorage for the API client (easy read, survives reload).
 *  - Mirrored as a non-httpOnly cookie so Next.js middleware can read it for
 *    server-side route protection without an extra API call.
 *
 * Note: never call these functions in server components (typeof window check
 * guards against accidental SSR invocation).
 */

const TOKEN_KEY    = "flexentia_token";
const USERNAME_KEY = "cms_username";

const ONE_DAY_SECONDS = 60 * 60 * 24;

// ── Token ────────────────────────────────────────────────────────────────────

export function setToken(token: string): void {
  if (typeof window === "undefined") return;
  localStorage.setItem(TOKEN_KEY, token);
  // Mirror in cookie for middleware route-guard (non-httpOnly, JS-readable)
  document.cookie = [
    `${TOKEN_KEY}=${token}`,
    "path=/",
    `max-age=${ONE_DAY_SECONDS}`,
    "SameSite=Strict",
  ].join("; ");
}

export function getToken(): string | null {
  if (typeof window === "undefined") return null;
  return localStorage.getItem(TOKEN_KEY);
}

export function clearToken(): void {
  if (typeof window === "undefined") return;
  localStorage.removeItem(TOKEN_KEY);
  document.cookie = `${TOKEN_KEY}=; path=/; expires=Thu, 01 Jan 1970 00:00:01 GMT; SameSite=Strict`;
}

// ── Username ─────────────────────────────────────────────────────────────────

export function setUsername(username: string): void {
  if (typeof window === "undefined") return;
  localStorage.setItem(USERNAME_KEY, username);
}

export function getUsername(): string | null {
  if (typeof window === "undefined") return null;
  return localStorage.getItem(USERNAME_KEY);
}

// ── Session ───────────────────────────────────────────────────────────────────

export function saveSession(token: string, username: string): void {
  setToken(token);
  setUsername(username);
}

export function clearSession(): void {
  clearToken();
  if (typeof window !== "undefined") {
    localStorage.removeItem(USERNAME_KEY);
  }
}

export function isAuthenticated(): boolean {
  return getToken() !== null;
}
