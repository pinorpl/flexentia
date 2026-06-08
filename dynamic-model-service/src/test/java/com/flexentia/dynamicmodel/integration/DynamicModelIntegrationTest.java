package com.flexentia.dynamicmodel.integration;

import com.flexentia.dynamicmodel.infrastructure.messaging.RecordEventPublisher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.boot.test.mock.mockito.MockBean;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test de integración del Dynamic Model Service.
 *
 * Estrategia:
 * - @SpringBootTest: carga el contexto completo.
 * - @AutoConfigureMockMvc: MockMvc con todos los filtros de seguridad activos.
 * - @Testcontainers + @ServiceConnection: PostgreSQL real; Flyway aplica V1 automáticamente.
 * - @MockBean RecordEventPublisher: aísla de RabbitMQ (RabbitAutoConfiguration excluida en application-test.yml).
 * - @WithMockUser(roles = "ADMIN"): simula usuario autenticado con rol ADMIN sin JWT real.
 *
 * Orden de tests: crea entidad → añade atributo → crea registro válido →
 *                 intenta registro inválido → lista registros.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("Dynamic Model Service — integración")
class DynamicModelIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES =
        new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("cms_db")
            .withUsername("cms_user")
            .withPassword("test_secret");

    @MockBean
    RecordEventPublisher eventPublisher;  // evita conexión real a RabbitMQ

    @Autowired
    MockMvc mockMvc;

    // ── 1. Crear entidad ──────────────────────────────────────────────────────

    @Test
    @Order(1)
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /entities → 201 con la entidad creada")
    void createEntity_returns201() throws Exception {
        mockMvc.perform(post("/api/v1/dynamic/entities")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name": "sucursal"}
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("sucursal"))
            .andExpect(jsonPath("$.id").isNotEmpty());
    }

    @Test
    @Order(2)
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /entities duplicado → 409 Conflict")
    void createEntity_duplicate_returns409() throws Exception {
        mockMvc.perform(post("/api/v1/dynamic/entities")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name": "sucursal"}
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.status").value(409));
    }

    // ── 2. Añadir atributo ────────────────────────────────────────────────────

    @Test
    @Order(3)
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /entities/{id}/attributes → 201 con el atributo creado")
    void addAttribute_returns201() throws Exception {
        // Recuperar el id de la entidad creada en el test 1
        String entityJson = mockMvc.perform(get("/api/v1/dynamic/entities")
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();

        // Extraer el primer id del array JSON (simplificado)
        String entityId = entityJson.split("\"id\":\"")[1].split("\"")[0];

        mockMvc.perform(post("/api/v1/dynamic/entities/" + entityId + "/attributes")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"attributeName": "direccion", "dataType": "STRING", "required": true}
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.attributeName").value("direccion"))
            .andExpect(jsonPath("$.dataType").value("STRING"))
            .andExpect(jsonPath("$.required").value(true));
    }

    // ── 3. Crear registro dinámico ────────────────────────────────────────────

    @Test
    @Order(4)
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /records/sucursal con campos válidos → 201")
    void createRecord_valid_returns201() throws Exception {
        mockMvc.perform(post("/api/v1/dynamic/records/sucursal")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "properties": {
                        "direccion": "Calle Falsa 123"
                      }
                    }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.entityName").value("sucursal"))
            .andExpect(jsonPath("$.properties.direccion").value("Calle Falsa 123"))
            .andExpect(jsonPath("$.id").isNotEmpty());
    }

    @Test
    @Order(5)
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /records/sucursal sin campo required → 400 Bad Request")
    void createRecord_missingRequired_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/dynamic/records/sucursal")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"properties": {}}
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("direccion")));
    }

    @Test
    @Order(6)
    @WithMockUser(roles = "ADMIN")
    @DisplayName("POST /records/sucursal con tipo incorrecto (NUMBER en vez de STRING) → 400")
    void createRecord_invalidType_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/dynamic/records/sucursal")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"properties": {"direccion": 999}}
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("STRING")));
    }

    // ── 4. Listar registros ───────────────────────────────────────────────────

    @Test
    @Order(7)
    @WithMockUser(roles = "USER")
    @DisplayName("GET /records/sucursal → 200 con lista de registros")
    void listRecords_returns200() throws Exception {
        mockMvc.perform(get("/api/v1/dynamic/records/sucursal"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isArray())
            .andExpect(jsonPath("$[0].entityName").value("sucursal"));
    }

    // ── 5. Seguridad ──────────────────────────────────────────────────────────

    @Test
    @Order(8)
    @WithMockUser(roles = "USER")
    @DisplayName("POST /entities con rol USER → 403 Forbidden")
    void createEntity_withUserRole_returns403() throws Exception {
        mockMvc.perform(post("/api/v1/dynamic/entities")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name": "not-allowed"}
                    """))
            .andExpect(status().isForbidden());
    }
}
