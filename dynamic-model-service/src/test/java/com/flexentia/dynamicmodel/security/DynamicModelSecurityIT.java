package com.flexentia.dynamicmodel.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Auditoría de seguridad del Dynamic Model Service — OWASP A01, A04.
 *
 * Verifica:
 * - A01 (Broken Access Control): peticiones sin autenticación → 401;
 *   usuario con rol USER en rutas POST → 403.
 * - A04 (Insecure Design): payload masivo en properties no provoca 5xx
 *   (el servicio debe responder 4xx o truncar, no caerse).
 *
 * Estrategia:
 * - @WithMockUser simula rol específico sin JWT real (integración de Spring Security).
 * - @MockBean RecordEventPublisher: aísla de RabbitMQ (excluido en application-test.yml).
 * - PostgreSQL real via Testcontainers + @ServiceConnection.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@DisplayName("Dynamic Model Service — auditoría de seguridad (OWASP A01, A04)")
class DynamicModelSecurityIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES =
        new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("cms_db")
            .withUsername("cms_user")
            .withPassword("test_secret");

    @MockBean
    com.flexentia.dynamicmodel.infrastructure.messaging.RecordEventPublisher recordEventPublisher;

    @Autowired
    MockMvc mockMvc;

    // ── A01: Access Control — Autenticación ───────────────────────────────────

    @Test
    @DisplayName("GET /entities sin autenticación → 401")
    void getEntities_noAuth_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/dynamic/entities"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /entities sin autenticación → 401")
    void postEntity_noAuth_returns401() throws Exception {
        mockMvc.perform(post("/api/v1/dynamic/entities")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"TestEntity","description":"desc"}
                    """))
            .andExpect(status().isUnauthorized());
    }

    // ── A01: Access Control — Autorización (roles) ────────────────────────────

    @Test
    @DisplayName("POST /entities con rol USER (sin ADMIN) → 403")
    @WithMockUser(roles = "USER")
    void postEntity_withUserRoleOnly_returns403() throws Exception {
        mockMvc.perform(post("/api/v1/dynamic/entities")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"ForbiddenEntity","description":"should be rejected"}
                    """))
            .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /entities con rol USER (readonly) → 200")
    @WithMockUser(roles = "USER")
    void getEntities_withUserRole_returns200() throws Exception {
        mockMvc.perform(get("/api/v1/dynamic/entities"))
            .andExpect(status().isOk());
    }

    // ── A04: Payload masivo en properties no colapsa el servicio ─────────────

    @Test
    @DisplayName("POST /records con properties JSONB masivo → no 5xx")
    @WithMockUser(roles = {"USER", "ADMIN"})
    void massivePayload_doesNotCrashService() throws Exception {
        // Primero crear la entidad para que el record tenga una entidad válida
        mockMvc.perform(post("/api/v1/dynamic/entities")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"PayloadTestEntity","description":"for payload test"}
                    """))
            .andExpect(status().isCreated());

        // Construir un properties con un valor de cadena de 50 KB
        String largeValue = "x".repeat(50_000);
        String body = """
            {
              "properties": {"field": "%s"},
              "coreRecordId": null
            }
            """.formatted(largeValue);

        // El servicio puede aceptarlo (201) o rechazarlo (4xx), pero NO debe devolver 5xx
        mockMvc.perform(post("/api/v1/dynamic/records/PayloadTestEntity")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(result ->
                org.assertj.core.api.Assertions.assertThat(
                    result.getResponse().getStatus()
                ).isNotIn(500, 502, 503, 504));
    }
}
