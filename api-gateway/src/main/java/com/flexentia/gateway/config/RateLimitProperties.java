package com.flexentia.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propiedades del rate limiter de autenticación, ligadas a {@code app.rate-limit.*}.
 *
 * Valores por defecto pensados para una API pública moderada:
 * - 5 req/s sostenidos, pico de 20 (burst para clientes legítimos con reintentos rápidos).
 * - En producción se puede afinar via variable de entorno o Kubernetes ConfigMap.
 */
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(
    int replenishRate,
    int burstCapacity,
    int requestedTokens
) {
    public RateLimitProperties {
        if (replenishRate <= 0) replenishRate = 5;
        if (burstCapacity  <= 0) burstCapacity  = 20;
        if (requestedTokens <= 0) requestedTokens = 1;
    }
}
