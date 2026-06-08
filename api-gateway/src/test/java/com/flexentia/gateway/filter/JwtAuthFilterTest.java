package com.flexentia.gateway.filter;

import com.flexentia.gateway.config.GatewayProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests unitarios del JwtAuthFilter con Mockito strict (modo por defecto de MockitoExtension).
 *
 * Estrategia: cada test stub-ea SOLO lo que su ruta de ejecución realmente invoca.
 * - chain.filter() se stub-ea solo cuando el filtro llega hasta ahí (rutas públicas y JWT válido).
 * - jwtDecoder.decode() se stub-ea solo cuando el filtro intenta decodificar (rutas protegidas).
 *
 * Se usa MockServerWebExchange (spring-test) para simular peticiones HTTP reactivas
 * sin levantar ningún contexto de Spring.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("JwtAuthFilter")
class JwtAuthFilterTest {

    @Mock private ReactiveJwtDecoder  jwtDecoder;
    @Mock private GatewayFilterChain  chain;

    private JwtAuthFilter filter;

    @BeforeEach
    void setUp() {
        GatewayProperties props = new GatewayProperties(
            List.of("/api/v1/auth/**", "/actuator/health", "/actuator/info", "/fallback/**")
        );
        filter = new JwtAuthFilter(jwtDecoder, props);
    }

    // ── Rutas públicas ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("rutas públicas")
    class PublicPathTests {

        @Test
        @DisplayName("bypass en ruta de autenticación (/api/v1/auth/**)")
        void authPath_bypassesJwtValidation() {
            var exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/v1/auth/login").build()
            );
            when(chain.filter(exchange)).thenReturn(Mono.empty());

            StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

            verify(jwtDecoder, never()).decode(anyString());
            verify(chain).filter(exchange);
        }

        @Test
        @DisplayName("bypass en ruta de actuator (/actuator/health)")
        void actuatorPath_bypassesJwtValidation() {
            var exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/actuator/health").build()
            );
            when(chain.filter(exchange)).thenReturn(Mono.empty());

            StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

            verify(jwtDecoder, never()).decode(anyString());
        }

        @Test
        @DisplayName("bypass en ruta de fallback (/fallback/503)")
        void fallbackPath_bypassesJwtValidation() {
            var exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/fallback/503").build()
            );
            when(chain.filter(exchange)).thenReturn(Mono.empty());

            StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

            verify(jwtDecoder, never()).decode(anyString());
        }
    }

    // ── JWT válido ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("JWT válido")
    class ValidJwtTests {

        @Test
        @DisplayName("pasa la petición y propaga X-User-Id, X-Username, X-User-Email")
        void validJwt_passesAndForwardsClaimsAsHeaders() {
            var exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/users/me")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer valid.jwt.token")
                    .build()
            );

            Jwt jwt = Jwt.withTokenValue("valid.jwt.token")
                .header("alg", "RS256")
                .subject("user-uuid-123")
                .claim("username", "alice")
                .claim("email", "alice@example.com")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();

            when(jwtDecoder.decode("valid.jwt.token")).thenReturn(Mono.just(jwt));
            // chain recibe el exchange MUTADO (con las cabeceras X-User-*), no el original
            when(chain.filter(any())).thenReturn(Mono.empty());

            StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

            verify(chain).filter(argThat(ex -> {
                HttpHeaders headers = ex.getRequest().getHeaders();
                return "user-uuid-123".equals(headers.getFirst("X-User-Id"))
                    && "alice".equals(headers.getFirst("X-Username"))
                    && "alice@example.com".equals(headers.getFirst("X-User-Email"));
            }));
        }
    }

    // ── JWT inválido o ausente ────────────────────────────────────────────────

    @Nested
    @DisplayName("JWT inválido o ausente")
    class InvalidJwtTests {

        @Test
        @DisplayName("devuelve 401 si no hay cabecera Authorization")
        void missingAuthHeader_returns401() {
            var exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/users/me").build()
            );

            StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
            verify(chain, never()).filter(any());
            verify(jwtDecoder, never()).decode(anyString());
        }

        @Test
        @DisplayName("devuelve 401 si la cabecera no comienza por 'Bearer '")
        void nonBearerAuthHeader_returns401() {
            var exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/users/me")
                    .header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz")
                    .build()
            );

            StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
            verify(chain, never()).filter(any());
        }

        @Test
        @DisplayName("devuelve 401 si el JWT está caducado o es inválido")
        void invalidJwt_returns401() {
            var exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/users/me")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer bad.token.here")
                    .build()
            );

            when(jwtDecoder.decode("bad.token.here"))
                .thenReturn(Mono.error(new JwtException("Token expired")));

            StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
            verify(chain, never()).filter(any());
        }
    }
}
