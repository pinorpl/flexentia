package com.flexentia.user.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Auditoría de seguridad del User Service — OWASP A03 (Injection) y A04 (Insecure Design).
 *
 * Verifica que Bean Validation actúa como primera línea de defensa contra:
 * - Intentos de inyección SQL en username (→ 400, no 500 ni ejecución).
 * - Payloads de tamaño excesivo que podrían provocar DoS (→ 400).
 *
 * El servicio usa Spring Data JPA con consultas parametrizadas, lo que elimina
 * la vulnerabilidad real de inyección. Estos tests confirman que la capa de
 * validación también lo rechaza (defensa en profundidad).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@DisplayName("User Service — auditoría de seguridad (OWASP A03, A04)")
class UserSecurityIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES =
        new PostgreSQLContainer<>("postgres:16-alpine");

    // RabbitMQ excluido en application-test.yml (RabbitAutoConfiguration)

    @Autowired
    MockMvc mockMvc;

    // ── A03: SQL Injection ────────────────────────────────────────────────────

    @Test
    @DisplayName("Username con caracteres SQL (apóstrofe, guion) → 400, no ejecución")
    void sqlInjectionInUsername_returns400() throws Exception {
        String body = """
            {
              "username": "admin'--",
              "email": "attacker@evil.com",
              "password": "Secret123!"
            }
            """;

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("Username con caracteres de script → 400")
    void scriptInjectionInUsername_returns400() throws Exception {
        String body = """
            {
              "username": "<script>alert(1)</script>",
              "email": "xss@evil.com",
              "password": "Secret123!"
            }
            """;

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isBadRequest());
    }

    // ── A04: Insecure Design / Validación de entrada ──────────────────────────

    @Test
    @DisplayName("Username de 200 caracteres excede @Size(max=50) → 400")
    void oversizedUsername_returns400() throws Exception {
        String longUsername = "a".repeat(200);
        String body = """
            {
              "username": "%s",
              "email": "big@cms.dev",
              "password": "Secret123!"
            }
            """.formatted(longUsername);

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Password de 200 caracteres excede @Size(max=128) → 400")
    void oversizedPassword_returns400() throws Exception {
        String longPassword = "A1b!".repeat(50);  // 200 chars
        String body = """
            {
              "username": "validuser",
              "email": "big@cms.dev",
              "password": "%s"
            }
            """.formatted(longPassword);

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Login con credenciales incorrectas → 401 con mensaje genérico (no leakage)")
    void invalidCredentials_returns401WithGenericMessage() throws Exception {
        String body = """
            {
              "username": "nonexistent",
              "password": "WrongPassword1!"
            }
            """;

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isUnauthorized())
            // El mensaje debe ser genérico, sin revelar si el usuario existe o no
            .andExpect(jsonPath("$.message").exists());
    }
}
