/**
 * src/app/api/[...proxy]/route.ts
 *
 * Runtime reverse-proxy: forward every /api/* request to the API Gateway.
 *
 * WHY a Route Handler instead of next.config.ts rewrites:
 *   next.config.ts is evaluated at BUILD TIME. When the Docker image is built,
 *   process.env.API_GATEWAY_URL is whatever the build environment has (typically
 *   the default "http://localhost:8080"), and that URL gets compiled into the
 *   standalone server — the runtime env var is completely ignored.
 *
 *   A Route Handler, on the other hand, runs at REQUEST TIME and reads
 *   process.env.API_GATEWAY_URL fresh on every request, making the proxy URL
 *   properly configurable via docker-compose / Kubernetes environment variables.
 *
 * Mapping:
 *   Browser  →  /api/v1/auth/login
 *   Handler  →  {API_GATEWAY_URL}/api/v1/auth/login
 *              (segments captured by [...proxy] = ["v1","auth","login"])
 */

import { NextRequest, NextResponse } from "next/server";

const GATEWAY = process.env.API_GATEWAY_URL ?? "http://localhost:8080";

// Headers that must NOT be forwarded (hop-by-hop per RFC 2616 §13.5.1)
const HOP_BY_HOP = new Set([
  "connection",
  "keep-alive",
  "proxy-authenticate",
  "proxy-authorization",
  "te",
  "trailers",
  "transfer-encoding",
  "upgrade",
  "host", // will be set correctly by fetch to the upstream
]);

async function proxyRequest(
  req: NextRequest,
  segments: string[],
): Promise<NextResponse> {
  // Reconstruct the full upstream URL preserving query string
  const target = `${GATEWAY}/api/${segments.join("/")}${req.nextUrl.search}`;

  // Forward request headers (strip hop-by-hop)
  const forwardHeaders: Record<string, string> = {};
  req.headers.forEach((value, key) => {
    if (!HOP_BY_HOP.has(key.toLowerCase())) {
      forwardHeaders[key] = value;
    }
  });

  // Forward body for methods that have one
  const hasBody = req.method !== "GET" && req.method !== "HEAD";
  const body = hasBody ? await req.arrayBuffer() : undefined;

  let upstream: Response;
  try {
    upstream = await fetch(target, {
      method: req.method,
      headers: forwardHeaders,
      body: body ? Buffer.from(body) : undefined,
    });
  } catch (err) {
    console.error(`[proxy] Failed to reach ${target}:`, err);
    return NextResponse.json(
      { status: 502, error: "Bad Gateway", message: "API Gateway unreachable" },
      { status: 502 },
    );
  }

  // Forward response headers (strip hop-by-hop)
  const responseHeaders = new Headers();
  upstream.headers.forEach((value, key) => {
    if (!HOP_BY_HOP.has(key.toLowerCase())) {
      responseHeaders.set(key, value);
    }
  });

  return new NextResponse(upstream.body, {
    status: upstream.status,
    statusText: upstream.statusText,
    headers: responseHeaders,
  });
}

// ── HTTP method handlers ──────────────────────────────────────────────────────

type RouteContext = { params: Promise<{ proxy: string[] }> };

export async function GET(req: NextRequest, ctx: RouteContext) {
  return proxyRequest(req, (await ctx.params).proxy);
}
export async function POST(req: NextRequest, ctx: RouteContext) {
  return proxyRequest(req, (await ctx.params).proxy);
}
export async function PUT(req: NextRequest, ctx: RouteContext) {
  return proxyRequest(req, (await ctx.params).proxy);
}
export async function PATCH(req: NextRequest, ctx: RouteContext) {
  return proxyRequest(req, (await ctx.params).proxy);
}
export async function DELETE(req: NextRequest, ctx: RouteContext) {
  return proxyRequest(req, (await ctx.params).proxy);
}
export async function OPTIONS(req: NextRequest, ctx: RouteContext) {
  return proxyRequest(req, (await ctx.params).proxy);
}
