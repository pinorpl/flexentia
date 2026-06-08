package com.flexentia.dynamicmodel.integration;

import com.flexentia.dynamicmodel.application.event.RecordCreatedEvent;
import com.flexentia.dynamicmodel.infrastructure.config.RabbitMQConfig;
import com.flexentia.dynamicmodel.infrastructure.elasticsearch.DynamicRecordElasticRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.elasticsearch.ElasticsearchContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Test de integración: verifica el pipeline completo
 *   RecordCreatedEvent → RabbitMQ → DynamicRecordIndexer → Elasticsearch.
 *
 * Estrategia:
 * - NO usa @ActiveProfiles("test"): toda la autoconfiguración está activa.
 * - Tres contenedores Testcontainers: PostgreSQL (JPA/Flyway), RabbitMQ, Elasticsearch.
 * - @DynamicPropertySource sobreescribe las URIs de conexión con las de los contenedores.
 * - RabbitTemplate envía el evento al exchange; DynamicRecordIndexer lo consume.
 * - Awaitility espera hasta 15 s a que el documento aparezca en el índice.
 *
 * Los tests son idempotentes: @BeforeEach vacía el índice antes de cada prueba.
 */
@SpringBootTest
@Testcontainers
@DisplayName("Elasticsearch Indexing — integración")
class ElasticsearchIndexingIntegrationTest {

    // ── Contenedores ──────────────────────────────────────────────────────────

    /** PostgreSQL necesario para el contexto JPA + Flyway. */
    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES =
        new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("cms_db")
            .withUsername("cms_user")
            .withPassword("test_secret");

    /**
     * RabbitMQ: usa credenciales por defecto del contenedor (guest/guest)
     * y vhost "/" en lugar del "cms" configurado en application.yml.
     * @DynamicPropertySource sobreescribe estas propiedades.
     */
    @Container
    static final RabbitMQContainer RABBITMQ =
        new RabbitMQContainer("rabbitmq:3-management-alpine");

    /**
     * Elasticsearch 8.x con seguridad desactivada (igual que en docker-compose.yml).
     * Memoria reducida a 256 MB para evitar OOM en entornos de CI.
     */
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
    }

    // ── Inyecciones ───────────────────────────────────────────────────────────

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private DynamicRecordElasticRepository elasticRepository;

    @BeforeEach
    void cleanIndex() {
        elasticRepository.deleteAll();
    }

    // ── Tests ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("mensaje en exchange → documento indexado en Elasticsearch")
    void publishedEvent_isIndexedInElasticsearch() {
        UUID recordId = UUID.randomUUID();
        RecordCreatedEvent event = new RecordCreatedEvent(
            recordId,
            "sucursal",
            Map.of("direccion", "Av. Test 42"),
            null
        );

        // Publicar al exchange: mismo flujo que RecordEventPublisher
        rabbitTemplate.convertAndSend(
            RabbitMQConfig.EXCHANGE_NAME,
            RabbitMQConfig.ROUTING_KEY_RECORD_CREATED,
            event
        );

        // Esperar hasta 15 s a que DynamicRecordIndexer consuma y persista
        await().atMost(15, TimeUnit.SECONDS)
            .pollInterval(500, TimeUnit.MILLISECONDS)
            .untilAsserted(() -> {
                var doc = elasticRepository.findById(recordId.toString());
                assertThat(doc).isPresent();
                assertThat(doc.get().getEntityName()).isEqualTo("sucursal");
                assertThat(doc.get().getProperties())
                    .containsEntry("direccion", "Av. Test 42");
                assertThat(doc.get().getIndexedAt()).isNotBlank();
            });
    }

    @Test
    @DisplayName("indexación es idempotente: reenvíos del mismo id → un solo documento")
    void idempotentIndexing_duplicateMessages_onlyOneDocument() {
        UUID recordId = UUID.randomUUID();
        RecordCreatedEvent event = new RecordCreatedEvent(
            recordId, "producto", Map.of("nombre", "Widget"), null
        );

        // Publicar dos veces el mismo evento (simula reenvío o at-least-once delivery)
        rabbitTemplate.convertAndSend(
            RabbitMQConfig.EXCHANGE_NAME, RabbitMQConfig.ROUTING_KEY_RECORD_CREATED, event);
        rabbitTemplate.convertAndSend(
            RabbitMQConfig.EXCHANGE_NAME, RabbitMQConfig.ROUTING_KEY_RECORD_CREATED, event);

        await().atMost(15, TimeUnit.SECONDS)
            .pollInterval(500, TimeUnit.MILLISECONDS)
            .untilAsserted(() ->
                // El mismo id sobreescribe el documento: debe haber exactamente uno
                assertThat(elasticRepository.findByEntityName("producto")).hasSize(1)
            );
    }

    @Test
    @DisplayName("mensaje con coreRecordId → campo persistido en el documento")
    void publishedEvent_withCoreRecordId_fieldIsIndexed() {
        UUID recordId = UUID.randomUUID();
        UUID coreId   = UUID.randomUUID();
        RecordCreatedEvent event = new RecordCreatedEvent(
            recordId, "orden", Map.of("estado", "PENDIENTE"), coreId
        );

        rabbitTemplate.convertAndSend(
            RabbitMQConfig.EXCHANGE_NAME, RabbitMQConfig.ROUTING_KEY_RECORD_CREATED, event);

        await().atMost(15, TimeUnit.SECONDS)
            .pollInterval(500, TimeUnit.MILLISECONDS)
            .untilAsserted(() -> {
                var doc = elasticRepository.findById(recordId.toString());
                assertThat(doc).isPresent();
                assertThat(doc.get().getCoreRecordId()).isEqualTo(coreId.toString());
            });
    }
}
