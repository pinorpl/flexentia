/**
 * api.ts — typed HTTP client for the Flexentia backend.
 *
 * All requests go through Next.js rewrites: /api/* → api-gateway.
 * The JWT is injected automatically from localStorage.
 * On 401, the session is cleared and the browser is redirected to /login.
 */

import { clearSession, getToken } from "./auth";

const BASE = "/api/v1";

// ── Internal fetch wrapper ────────────────────────────────────────────────────

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = getToken();

  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    ...(init.headers as Record<string, string>),
  };
  if (token) headers["Authorization"] = `Bearer ${token}`;

  const res = await fetch(`${BASE}${path}`, { ...init, headers });

  if (res.status === 401) {
    clearSession();
    if (typeof window !== "undefined") window.location.href = "/login";
    throw new Error("Session expired — redirecting to login");
  }

  if (!res.ok) {
    let message = `Error ${res.status}`;
    try {
      const body = await res.json();
      message = body.message ?? body.error ?? message;
    } catch {
      // ignore parse errors
    }
    throw new Error(message);
  }

  if (res.status === 204) return undefined as T;
  return res.json() as Promise<T>;
}

// ── Response types ────────────────────────────────────────────────────────────

export interface AuthResponse {
  token:      string;
  tokenType:  string;
  expiresIn:  number;
  username:   string;
}

export interface AttributeDefinitionResponse {
  id:            string;
  attributeName: string;
  dataType:      "STRING" | "NUMBER" | "BOOLEAN" | "DATE";
  required:      boolean;
}

export interface EntityDefinitionResponse {
  id:         string;
  name:       string;
  createdAt:  string;
  attributes: AttributeDefinitionResponse[];
}

export interface DynamicRecordResponse {
  id:           string;
  entityId:     string;
  entityName:   string;
  coreRecordId: string | null;
  properties:   Record<string, unknown>;
  createdAt:    string;
}

// ── Auth ──────────────────────────────────────────────────────────────────────

export const authApi = {
  login(username: string, password: string) {
    return request<AuthResponse>("/auth/login", {
      method: "POST",
      body: JSON.stringify({ username, password }),
    });
  },

  register(username: string, email: string, password: string) {
    return request<AuthResponse>("/auth/register", {
      method: "POST",
      body: JSON.stringify({ username, email, password }),
    });
  },
};

// ── Entity definitions ────────────────────────────────────────────────────────

export const entitiesApi = {
  findAll() {
    return request<EntityDefinitionResponse[]>("/dynamic/entities");
  },

  findById(entityId: string) {
    return request<EntityDefinitionResponse>(`/dynamic/entities/${entityId}`);
  },

  create(name: string) {
    return request<EntityDefinitionResponse>("/dynamic/entities", {
      method: "POST",
      body: JSON.stringify({ name }),
    });
  },

  addAttribute(
    entityId:      string,
    attributeName: string,
    dataType:      string,
    required:      boolean,
  ) {
    return request<AttributeDefinitionResponse>(
      `/dynamic/entities/${entityId}/attributes`,
      {
        method: "POST",
        body: JSON.stringify({ attributeName, dataType, required }),
      },
    );
  },
};

// ── Dynamic records ───────────────────────────────────────────────────────────

export const recordsApi = {
  findAll(entityName: string) {
    return request<DynamicRecordResponse[]>(
      `/dynamic/records/${entityName}`,
    );
  },

  create(
    entityName:   string,
    properties:   Record<string, unknown>,
    coreRecordId?: string,
  ) {
    return request<DynamicRecordResponse>(
      `/dynamic/records/${entityName}`,
      {
        method: "POST",
        body: JSON.stringify({
          properties,
          coreRecordId: coreRecordId ?? null,
        }),
      },
    );
  },
};
