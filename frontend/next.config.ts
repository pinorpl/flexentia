import type { NextConfig } from "next";

/**
 * next.config.ts
 *
 * ⚠️  NOTE: do NOT add rewrites() for /api/* proxying here.
 *
 * next.config.ts is evaluated at BUILD TIME, so process.env.API_GATEWAY_URL
 * would be baked into the standalone bundle with whatever value the CI/build
 * environment had — ignoring the runtime docker-compose env var entirely.
 *
 * The proxy is implemented as a Next.js Route Handler instead:
 *   src/app/api/[...proxy]/route.ts
 * That file reads API_GATEWAY_URL at request time, so it works correctly
 * with any runtime configuration (local dev, Docker, Kubernetes).
 */
const nextConfig: NextConfig = {
  // Standalone output: generates server.js + trimmed node_modules for Docker
  output: "standalone",
};

export default nextConfig;
