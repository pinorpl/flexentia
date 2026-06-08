package com.flexentia.dynamicmodel.integration;

import com.flexentia.dynamicmodel.infrastructure.config.RabbitMQConfig;
import com.flexentia.dynamicmodel.infrastructure.elasticsearch.DynamicRecordElasticRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.mockito.Mockito;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.elasticsearch.ElasticsearchContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests de consistencia de datos entre PostgreSQL, RabbitMQ y Elasticsearch.
 *
 * Verifica el pipeline completo:
 *   POST /records → PostgreSQL + RabbitMQ → DynamicRecordIndexer → Elasticsearch
 *
 * Cada test usa una entidad con nombre único para evitar colisiones entre pruebas.
 * Los tres contenedores (Postgres, RabbitMQ, Elasticsearch) se levantan una sola
 * vez para toda la clase (static @Container) y se reutilizan entre tests.
 *
 * Configuración de retry reducida vía @DynamicPropertySource para acelerar los
 * tests (3 intentos × 500 ms de backoff inicial ≈ 1.5 s hasta DLQ en caso de fallo).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("Consistencia de datos — PostgreSQL / RabbitMQ / Elasticsearch")
class DynamicRecordConsistencyIT {

    // ── Contenedores ──────────────────────────────────────────────────────────

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES =
        new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("cms_db")
            .withUsername("cms_user")
            .withPassword("test_secret");

    @Container
    static final RabbitMQContainer RABBITMQ =
        new RabbitMQContainer("rabbitmq:3-management-alpine");

    @Container
    static final ElasticsearchContainer ELASTICSEARCH =
        new ElasticsearchContainer(
            "docker.elastic.co/elasticsearch/elasticsearch:8.15.3")
            .withEnv("xpack.security.enabled", "false")
            .withEnv("xpack.security.http.ssl.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m");

    @DynamicPropertySource
    static void overrideProperties(DynamicPropertyRegistry registry) {
        // RabbitMQ — vhost "/" en lugar del "cms" del application.yml
        registry.add("spring.rabbitmq.host",         RABBITMQ::getHost);
        registry.add("spring.rabbitmq.port",         RABBITMQ::getAmqpPort);
        registry.add("spring.rabbitmq.username",     () -> "guest");
        registry.add("spring.rabbitmq.password",     () -> "guest");
        registry.add("spring.rabbitmq.virtual-host", () -> "/");
        // Elasticsearch
        registry.add("spring.elasticsearch.uris",
            () -> "http://" + ELASTICSEARCH.getHttpHostAddress());
        // Retry reducido para acelerar los tests de fallo
        registry.add("spring.rabbitmq.listener.simple.retry.max-attempts",  () -> "3");
        registry.add("spring.rabbitmq.listener.simple.retry.initial-interval", () -> "500");
        registry.add("spring.rabbitmq.listener.simple.retry.multiplier",    () -> "2.0");
        registry.add("spring.rabbitmq.listener.simple.retry.max-interval",  () -> "2000");
    }

    // ── Inyecciones ───────────────────────────────────────────────────────────

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private DynamicRecordElasticRepository elasticRepository;

    /**
     * Spy sobre el repositorio de Elasticsearch.
     * En los tests normales delega al bean real; en el Test 3 se configura
     * para que siempre lance excepción, simulando un fallo permanente de ES.
     */
    @SpyBean
    private DynamicRecordElasticRepository elasticRepositorySpy;

    // ── Ciclo de vida ─────────────────────────────────────────────────────────

    @BeforeEach
    void cleanStores() {
        elasticRepository.deleteAll();
    }

    @AfterEach
    void resetSpy() {
        // Imprescindible tras el Test 3: deja el spy en modo "delegación real"
        // para no interferir con otros tests de la suite.
        Mockito.reset(elasticRepositorySpy);
    }

    // ── Tests ─────────────────────────────────────────────────────────────────

    /**
     * Test 1 — Consistencia completa (happy path).
     *
     * Crea una entidad y un registro. Verifica que:
     * 1. El registro existe en PostgreSQL (via JPA).
     * 2. El documento aparece en Elasticsearch dentro de 30 s (via Awaitility).
     */
    @Test
    @Order(1)
    @WithMockUser(roles = "ADMIN")
    @DisplayName("T1: registro creado → consistente en PostgreSQL y Elasticsearch")
    void shouldIndexRecordSuccessfullyAndBeConsistent() throws Exception {
        String entityName = "consistency-t1-" + UUID.randomUUID().toString().substring(0, 8);
        setupEntity(entityName, "nombre", "STRING");

        // Crear registro y capturar el id retornado por la API
        String responseJson = mockMvc.perform(post("/api/v1/dynamic/records/" + entityName)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"properties": {"nombre": "Test T1"}}
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNotEmpty())
            .andReturn().getResponse().getContentAsString();

        String recordId = extractJsonField(responseJson, "id");

        // ── Verificar en PostgreSQL (via GET endpoint — estado canónico) ─────
        mockMvc.perform(get("/api/v1/dynamic/records/" + entityName + "/" + recordId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(recordId));

        // ── Esperar consistencia en Elasticsearch (max 30 s) ─────────────────
        await().atMost(30, TimeUnit.SECONDS)
            .pollInterval(500, TimeUnit.MILLISECONDS)
            .untilAsserted(() -> {
                var doc = elasticRepository.findById(recordId);
                assertThat(doc).isPresent();
                assertThat(doc.get().getEntityName()).isEqualTo(entityName);
                assertThat(doc.get().getProperties()).containsEntry("nombre", "Test T1");
            });
    }

    /**
     * Test 2 — Resiliencia: ES temporalmente caído.
     *
     * Pausa el contenedor de Elasticsearch para simular una interrupción.
     * El registro se guarda en PostgreSQL y el mensaje queda en la cola RabbitMQ.
     * Tras reanudar ES dentro de la ventana de reintentos, el indexador procesa
     * el mensaje y el documento acaba indexado.
     *
     * Timing con retry.initial-interval=500ms (2 intentos fallan, el 3.º triunfa):
     *   t=0   → intento 1 falla (ES pausado)
     *   t=500 ms → intento 2 falla (ES pausado)
     *   t=1s  → test reanuda ES
     *   t=1.5s → intento 3 → ES responde → éxito
     */
    @Test
    @Order(2)
    @WithMockUser(roles = "ADMIN")
    @DisplayName("T2: ES temporalmente caído → reintento automático y consistencia eventual")
    void shouldRetryAndEventuallyIndexWhenElasticsearchIsDown() throws Exception {
        String entityName = "consistency-t2-" + UUID.randomUUID().toString().substring(0, 8);
        setupEntity(entityName, "campo", "STRING");

        // Pausar ES antes de publicar el mensaje
        ELASTICSEARCH.getDockerClient()
            .pauseContainerCmd(ELASTICSEARCH.getContainerId())
            .exec();

        String responseJson;
        try {
            responseJson = mockMvc.perform(post("/api/v1/dynamic/records/" + entityName)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"properties": {"campo": "valor-t2"}}
                        """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

            // Esperar a que los primeros reintentos fallen antes de reanudar ES
            Thread.sleep(1_000);

        } finally {
            // Reanudar ES dentro de la ventana de reintentos
            ELASTICSEARCH.getDockerClient()
                .unpauseContainerCmd(ELASTICSEARCH.getContainerId())
                .exec();
        }

        String recordId = extractJsonField(responseJson, "id");

        // El registro debe estar en PostgreSQL inmediatamente (guardado en la misma transacción HTTP)
        mockMvc.perform(get("/api/v1/dynamic/records/" + entityName + "/" + recordId))
            .andExpect(status().isOk());

        // Esperar hasta que el reintento exitoso indexe el documento
        await().atMost(30, TimeUnit.SECONDS)
            .pollInterval(500, TimeUnit.MILLISECONDS)
            .untilAsserted(() -> {
                var doc = elasticRepository.findById(recordId);
                assertThat(doc).isPresent();
                assertThat(doc.get().getProperties()).containsEntry("campo", "valor-t2");
            });
    }

    /**
     * Test 3 — DLQ: fallo permanente agota reintentos.
     *
     * Configura el spy del repositorio para que siempre lance excepción,
     * simulando un ES permanentemente inaccesible. Tras 3 intentos (~1.5 s),
     * Spring AMQP rechaza el mensaje con requeue=false y RabbitMQ lo enruta
     * al Dead Letter Exchange → {@code dynamic.records.dlq}.
     *
     * Verificaciones:
     * - El mensaje aparece en la DLQ.
     * - El documento NO está indexado en Elasticsearch.
     */
    @Test
    @Order(3)
    @WithMockUser(roles = "ADMIN")
    @DisplayName("T3: fallos permanentes → mensaje en DLQ, sin documento en ES")
    void shouldSendToDLQWhenMaxRetriesExceeded() throws Exception {
        String entityName = "consistency-t3-" + UUID.randomUUID().toString().substring(0, 8);
        setupEntity(entityName, "dato", "STRING");

        // Forzar fallo permanente en el indexador vía spy
        doThrow(new RuntimeException("ES permanentemente no disponible"))
            .when(elasticRepositorySpy).save(any());

        String responseJson = mockMvc.perform(post("/api/v1/dynamic/records/" + entityName)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"properties": {"dato": "valor-t3"}}
                    """))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();

        String recordId = extractJsonField(responseJson, "id");

        // El registro debe persistir en PostgreSQL aunque el indexado en ES falle
        mockMvc.perform(get("/api/v1/dynamic/records/" + entityName + "/" + recordId))
            .andExpect(status().isOk());

        // Esperar a que el mensaje aparezca en la DLQ (max 20 s)
        // rabbitTemplate.receive() bloquea hasta el timeout indicado (ms)
        Message dlqMessage = await()
            .atMost(20, TimeUnit.SECONDS)
            .until(
                () -> rabbitTemplate.receive(RabbitMQConfig.DLQ_NAME, 2_000),
                msg -> msg != null
            );

        assertThat(dlqMessage).as("El mensaje debe haberse enrutado a la DLQ").isNotNull();

        // El documento NO debe estar en Elasticsearch
        assertThat(elasticRepository.findById(recordId))
            .as("No debe existir documento en ES cuando el indexador siempre falla")
            .isEmpty();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /** Crea una entidad con un atributo STRING requerido. */
    private void setupEntity(String entityName, String attrName, String dataType)
            throws Exception {
        mockMvc.perform(post("/api/v1/dynamic/entities")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name": "%s"}
                    """.formatted(entityName)))
            .andExpect(status().isCreated());

        // Obtener el id de la entidad para agregar el atributo
        MvcResult result = mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .get("/api/v1/dynamic/entities"))
            .andExpect(status().isOk())
            .andReturn();

        String entityId = extractEntityIdByName(result.getResponse().getContentAsString(), entityName);

        mockMvc.perform(post("/api/v1/dynamic/entities/" + entityId + "/attributes")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"attributeName": "%s", "dataType": "%s", "required": true}
                    """.formatted(attrName, dataType)))
            .andExpect(status().isCreated());
    }

    /** Extrae el valor de un campo JSON de primer nivel (String). */
    private String extractJsonField(String json, String field) {
        // Búsqueda simple: "field":"value"
        String marker = "\"" + field + "\":\"";
        int start = json.indexOf(marker) + marker.length();
        int end   = json.indexOf("\"", start);
        return json.substring(start, end);
    }

    /** Extrae el id de la entidad con el nombre indicado del array JSON de respuesta. */
    private String extractEntityIdByName(String json, String entityName) {
        // Busca el bloque que contiene el nombre y extrae su id
        int nameIdx = json.indexOf("\"" + entityName + "\"");
        // El id puede estar antes o después del name en el objeto; buscamos hacia atrás
        String beforeName = json.substring(0, nameIdx);
        int idMarkerIdx   = beforeName.lastIndexOf("\"id\":\"");
        int idStart       = idMarkerIdx + "\"id\":\"".length();
        int idEnd         = json.indexOf("\"", idStart);
        return json.substring(idStart, idEnd);
    }
}
