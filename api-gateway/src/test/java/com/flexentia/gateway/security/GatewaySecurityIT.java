package com.flexentia.gateway.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Auditoría de seguridad del API Gateway — OWASP A01, A07.
 *
 * Verifica que JwtAuthFilter rechaza correctamente tokens ausentes/inválidos
 * y que las cabeceras de seguridad HTTP están presentes.
 *
 * Estrategia:
 * - @MockBean ReactiveJwtDecoder: reemplaza el bean real (evita que JwtDecoderConfig
 *   intente cargar la clave RSA de classpath durante el test).
 * - El mock se configura en @BeforeEach para simular validación exitosa o fallida.
 * - Los downstream apuntan a localhost:1; JwtAuthFilter rechaza los tokens inválidos
 *   antes de intentar el routing, así que no se necesitan los servicios levantados.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("Gateway — seguridad JWT y cabeceras HTTP")
class GatewaySecurityIT {

    private static final String VALID_TOKEN   = "valid.test.token";
    private static final String EXPIRED_TOKEN = "expired.test.token";
    private static final String BAD_SIG_TOKEN = "badsig.test.token";

    @MockBean
    ReactiveJwtDecoder jwtDecoder;

    @Autowired
    WebTestClient webTestClient;

    @BeforeEach
    void configureMock() {
        // Token válido → devuelve un JWT con claims de usuario ADMIN
        Jwt validJwt = Jwt.withTokenValue(VALID_TOKEN)
            .header("alg", "RS256")
            .subject("test-user-id")
            .claim("username", "testuser")
            .claim("email", "test@cms.dev")
            .claim("roles", List.of("USER", "ADMIN"))
            .issuer("flexentia")
            .issuedAt(Instant.now().minusSeconds(60))
            .expiresAt(Instant.now().plusSeconds(3600))
            .build();

        // Token expirado → JwtException (equivalente al error real de Nimbus)
        when(jwtDecoder.decode(VALID_TOKEN)).thenReturn(Mono.just(validJwt));
        when(jwtDecoder.decode(EXPIRED_TOKEN))
            .thenReturn(Mono.error(new JwtException("JWT expired")));
        when(jwtDecoder.decode(BAD_SIG_TOKEN))
            .thenReturn(Mono.error(new JwtException("Signature verification failed")));
        // Cualquier otro token desconocido → también falla
        when(jwtDecoder.decode(anyString()))
            .thenReturn(Mono.error(new JwtException("Invalid token")));
        // Re-aplicar casos específicos (deben ir DESPUÉS del anyString catch-all)
        when(jwtDecoder.decode(VALID_TOKEN)).thenReturn(Mono.just(validJwt));
        when(jwtDecoder.decode(EXPIRED_TOKEN))
            .thenReturn(Mono.error(new JwtException("JWT expired")));
        when(jwtDecoder.decode(BAD_SIG_TOKEN))
            .thenReturn(Mono.error(new JwtException("Signature verification failed")));
    }

    // ── Tests de autenticación ────────────────────────────────────────────────

    @Test
    @DisplayName("Ruta protegida sin Authorization → 401")
    void protectedRoute_noAuthHeader_returns401() {
        webTestClient.get()
            .uri("/api/v1/users/me")
            .exchange()
            .expectStatus().isUnauthorized();
    }

    @Test
    @DisplayName("Ruta protegida con 'Basic' en lugar de 'Bearer' → 401")
    void protectedRoute_basicAuthHeader_returns401() {
        webTestClient.get()
            .uri("/api/v1/users/me")
            .header("Authorization", "Basic dXNlcjpwYXNz")
            .exchange()
            .expectStatus().isUnauthorized();
    }

    @Test
    @DisplayName("JWT expirado → 401")
    void expiredJwt_returns401() {
        webTestClient.get()
            .uri("/api/v1/users/me")
            .header("Authorization", "Bearer " + EXPIRED_TOKEN)
            .exchange()
            .expectStatus().isUnauthorized();
    }

    @Test
    @DisplayName("JWT con firma inválida → 401")
    void invalidSignatureJwt_returns401() {
        webTestClient.get()
            .uri("/api/v1/users/me")
            .header("Authorization", "Bearer " + BAD_SIG_TOKEN)
            .exchange()
            .expectStatus().isUnauthorized();
    }

    @Test
    @DisplayName("JWT válido en ruta protegida → pasa el filtro (downstream puede retornar 503)")
    void validJwt_protectedRoute_passesAuthFilter() {
        webTestClient.get()
            .uri("/api/v1/users/me")
            .header("Authorization", "Bearer " + VALID_TOKEN)
            .exchange()
            // El filtro JWT pasa: downstream no disponible → 503 (no 401)
            .expectStatus().value(status ->
                org.assertj.core.api.Assertions.assertThat(status).isNotEqualTo(401));
    }

    // ── Tests de rutas públicas ───────────────────────────────────────────────

    @Test
    @DisplayName("/actuator/health es público — sin token → 200")
    void publicRoute_healthCheck_noTokenRequired() {
        webTestClient.get()
            .uri("/actuator/health")
            .exchange()
            .expectStatus().isOk();
    }

    @Test
    @DisplayName("/fallback/503 es público — sin token → no 401")
    void publicRoute_fallback_noTokenRequired() {
        webTestClient.get()
            .uri("/fallback/503")
            .exchange()
            .expectStatus().value(status ->
                org.assertj.core.api.Assertions.assertThat(status).isNotEqualTo(401));
    }

    // ── Tests de cabeceras de seguridad ──────────────────────────────────────

    @Test
    @DisplayName("X-Content-Type-Options: nosniff presente")
    void securityHeader_xContentTypeOptions_present() {
        webTestClient.get()
            .uri("/actuator/health")
            .exchange()
            .expectHeader().valueEquals("X-Content-Type-Options", "nosniff");
    }

    @Test
    @DisplayName("X-Frame-Options presente")
    void securityHeader_xFrameOptions_present() {
        webTestClient.get()
            .uri("/actuator/health")
            .exchange()
            .expectHeader().exists("X-Frame-Options");
    }

    @Test
    @DisplayName("Content-Security-Policy presente")
    void securityHeader_csp_present() {
        webTestClient.get()
            .uri("/actuator/health")
            .exchange()
            .expectHeader().exists("Content-Security-Policy");
    }
}
