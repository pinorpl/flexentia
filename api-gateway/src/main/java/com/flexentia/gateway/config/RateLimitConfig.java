package com.flexentia.gateway.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import reactor.core.publisher.Mono;

import java.util.Objects;

/**
 * Configuración del rate limiting para rutas de autenticación.
 *
 * Usa el algoritmo Token Bucket de Spring Cloud Gateway sobre Redis (Lettuce reactivo).
 * El filtro {@code RequestRateLimiter} en application.yml referencia estos beans.
 *
 * Parámetros del bucket (ajustables via variables de entorno):
 * - replenishRate: tokens que se añaden por segundo de forma sostenida.
 * - burstCapacity: máximo de tokens acumulables (pico máximo permitido).
 * - requestedTokens: tokens consumidos por request (siempre 1 para auth).
 *
 * Ejemplo con los defaults: un usuario puede hacer hasta 20 requests de golpe
 * (burstCapacity) y luego 5 por segundo de forma sostenida (replenishRate).
 * Al 429 el cliente debe esperar que el bucket se recargue.
 *
 * KeyResolver por IP: identifica al cliente por la IP real del request.
 * Detrás de un proxy/load balancer en AKS, configurar
 * {@code server.forward-headers-strategy=native} para que Spring use
 * X-Forwarded-For en lugar de la IP del pod.
 */
@Configuration
public class RateLimitConfig {

    /**
     * Bean de rate limiter para rutas de autenticación (/api/v1/auth/**).
     * Referenciado en application.yml como {@code #{@authRateLimiter}}.
     *
     * @ConditionalOnBean: solo se crea si Redis está disponible en el contexto.
     * Esto permite arrancar el gateway (y los tests) sin Redis, con el rate limiter
     * inactivo. En producción Redis siempre está presente.
     */
    @Bean
    @ConditionalOnBean(ReactiveStringRedisTemplate.class)
    public RedisRateLimiter authRateLimiter(RateLimitProperties props) {
        return new RedisRateLimiter(
            props.replenishRate(),
            props.burstCapacity(),
            props.requestedTokens()
        );
    }

    /**
     * Identifica cada cliente por su dirección IP.
     * Referenciado en application.yml como {@code #{@ipKeyResolver}}.
     */
    @Bean
    public KeyResolver ipKeyResolver() {
        return exchange -> Mono.just(
            Objects.requireNonNull(
                exchange.getRequest().getRemoteAddress(),
                "Cannot resolve client IP for rate limiting"
            ).getAddress().getHostAddress()
        );
    }
}
