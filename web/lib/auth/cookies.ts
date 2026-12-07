import type { TokenResponse } from "@/lib/api/types";

/**
 * Tokens live in first-party cookies so both the client and the Next.js
 * middleware (which guards the dashboard routes) can see them.
 */
export const ACCESS_TOKEN_COOKIE = "app_access_token";
export const REFRESH_TOKEN_COOKIE = "app_refresh_token";

const ACCESS_MAX_AGE = 15 * 60;
const REFRESH_MAX_AGE = 7 * 24 * 60 * 60;

function isBrowser(): boolean {
  return typeof document !== "undefined";
}

export function readCookie(name: string): string | null {
  if (!isBrowser()) {
    return null;
  }
  const prefix = `${name}=`;
  const entry = document.cookie
    .split("; ")
    .find((row) => row.startsWith(prefix));
  return entry ? decodeURIComponent(entry.slice(prefix.length)) : null;
}

function writeCookie(name: string, value: string, maxAge: number): void {
  if (!isBrowser()) {
    return;
  }
  const secure = window.location.protocol === "https:" ? "; Secure" : "";
  document.cookie = `${name}=${encodeURIComponent(
    value,
  )}; Path=/; Max-Age=${maxAge}; SameSite=Lax${secure}`;
}

function deleteCookie(name: string): void {
  if (!isBrowser()) {
    return;
  }
  document.cookie = `${name}=; Path=/; Max-Age=0; SameSite=Lax`;
}

export function storeTokens(tokens: TokenResponse): void {
  writeCookie(ACCESS_TOKEN_COOKIE, tokens.accessToken, ACCESS_MAX_AGE);
  // The refresh token's own lifetime (7 days) is enforced by the API.
  writeCookie(REFRESH_TOKEN_COOKIE, tokens.refreshToken, REFRESH_MAX_AGE);
}

export function clearTokens(): void {
  deleteCookie(ACCESS_TOKEN_COOKIE);
  deleteCookie(REFRESH_TOKEN_COOKIE);
}
