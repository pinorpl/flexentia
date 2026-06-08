package com.flexentia.gateway.filter;

import com.flexentia.gateway.config.GatewayProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Filtro global de autenticación JWT.
 *
 * Orden -1: se ejecuta antes de cualquier filtro de ruta (orden 0..N).
 *
 * Flujo:
 *   1. Si la ruta está en {@code app.gateway.public-paths} → pasa sin validar.
 *   2. Si no hay cabecera {@code Authorization: Bearer <token>} → 401.
 *   3. Decodifica/valida el JWT con {@link ReactiveJwtDecoder}.
 *      - OK  → enriquece la petición con cabeceras {@code X-User-Id}, {@code X-Username},
 *              {@code X-User-Email} y continúa la cadena.
 *      - KO  → 401 con JSON de error.
 *
 * Las cabeceras {@code X-User-*} permiten que los microservicios downstream
 * obtengan el contexto del usuario sin necesidad de re-validar el JWT.
 */
@Slf4j
@Component
public class JwtAuthFilter implements GlobalFilter, Ordered {

    private static final String BEARER_PREFIX  = "Bearer ";
    private static final String HEADER_USER_ID    = "X-User-Id";
    private static final String HEADER_USERNAME   = "X-Username";
    private static final String HEADER_USER_EMAIL = "X-User-Email";

    private final ReactiveJwtDecoder jwtDecoder;
    private final List<PathPattern>  publicPatterns;

    /**
     * Constructor explícito: compila los patrones de ruta pública en el momento
     * de creación del bean para evitar el costo por request.
     */
    public JwtAuthFilter(ReactiveJwtDecoder jwtDecoder, GatewayProperties gatewayProperties) {
        this.jwtDecoder     = jwtDecoder;
        PathPatternParser parser = new PathPatternParser();
        this.publicPatterns = gatewayProperties.publicPaths().stream()
            .map(parser::parse)
            .toList();
    }

    // ── GlobalFilter ─────────────────────────────────────────────────────────

    @Override
    public int getOrder() {
        return -1;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // Paso 1: ruta pública → sin autenticación
        if (isPublicPath(exchange)) {
            return chain.filter(exchange);
        }

        // Paso 2: extraer Bearer token
        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            log.debug("Missing or malformed Authorization header for path: {}",
                exchange.getRequest().getPath());
            return writeUnauthorized(exchange, "Missing or invalid Authorization header");
        }

        String token = authHeader.substring(BEARER_PREFIX.length());

        // Paso 3: validar token y propagar contexto downstream
        //
        // onErrorResume está al FINAL de la cadena (tipo Mono<Void>) y es TYPE-AWARE:
        // - JwtException       → el token es inválido/expirado → 401.
        // - Cualquier otra ex  → error de servicio downstream (403, 500, red) → se
        //   re-lanza para que Spring Cloud Gateway lo gestione con su código real.
        //
        // Si pusiéramos onErrorResume sin filtro de tipo, un 403 de dynamic-model-service
        // se convertiría en 401, ocultando el error real al cliente.
        return jwtDecoder.decode(token)
            .flatMap(jwt -> {
                String userId    = jwt.getSubject();
                String username  = jwt.getClaimAsString("username");
                String userEmail = jwt.getClaimAsString("email");

                log.debug("JWT validated — user: {}, path: {}", username,
                    exchange.getRequest().getPath());

                // Construir cabeceras mutables explícitas.
                //
                // exchange.mutate().request(req -> req.header(...)) lanza
                // UnsupportedOperationException en el filtro orden -1 porque las
                // cabeceras Netty son read-only antes de que el routing las procese.
                //
                // La solución es crear un HttpHeaders mutable (nueva LinkedMultiValueMap
                // internamente) copiando todas las cabeceras originales, añadir las
                // X-User-* y envolverlas con ServerHttpRequestDecorator.
                HttpHeaders enrichedHeaders = new HttpHeaders();
                enrichedHeaders.addAll(exchange.getRequest().getHeaders());
                enrichedHeaders.set(HEADER_USER_ID,    userId    != null ? userId    : "");
                enrichedHeaders.set(HEADER_USERNAME,   username  != null ? username  : "");
                enrichedHeaders.set(HEADER_USER_EMAIL, userEmail != null ? userEmail : "");

                ServerHttpRequest decoratedRequest = new ServerHttpRequestDecorator(exchange.getRequest()) {
                    @Override
                    public HttpHeaders getHeaders() {
                        return enrichedHeaders;
                    }
                };

                return chain.filter(exchange.mutate().request(decoratedRequest).build());
            })
            .onErrorResume(ex -> {
                if (ex instanceof JwtException) {
                    log.debug("JWT validation failed [{}]: {}", ex.getClass().getSimpleName(), ex.getMessage());
                    return writeUnauthorized(exchange, "Invalid or expired JWT");
                }
                // Downstream or infrastructure error — log and re-throw so the real
                // HTTP status (403, 500, 502…) reaches the client unchanged.
                log.debug("Error propagated from downstream [{}]: {}", ex.getClass().getSimpleName(), ex.getMessage());
                return Mono.error(ex);
            });
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private boolean isPublicPath(ServerWebExchange exchange) {
        var requestPath = exchange.getRequest().getPath();
        return publicPatterns.stream().anyMatch(p -> p.matches(requestPath));
    }

    private Mono<Void> writeUnauthorized(ServerWebExchange exchange, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        String body = """
            {"status":401,"error":"Unauthorized","message":"%s"}"""
            .formatted(message);

        DataBuffer buffer = response.bufferFactory()
            .wrap(body.getBytes(StandardCharsets.UTF_8));

        return response.writeWith(Mono.just(buffer));
    }
}
