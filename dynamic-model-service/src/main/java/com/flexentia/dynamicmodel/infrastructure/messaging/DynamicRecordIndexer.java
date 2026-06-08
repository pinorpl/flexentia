package com.flexentia.dynamicmodel.infrastructure.messaging;

import com.flexentia.dynamicmodel.infrastructure.elasticsearch.DynamicRecordDocument;
import com.flexentia.dynamicmodel.infrastructure.elasticsearch.DynamicRecordElasticRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Consumidor AMQP que indexa registros dinámicos en Elasticsearch.
 *
 * Flujo normal:
 *   RabbitMQ → DynamicRecordMessage → DynamicRecordDocument → Elasticsearch
 *
 * Flujo de fallo:
 *   Las excepciones se propagan para que Spring AMQP aplique el retry configurado
 *   en application.yml (max-attempts, backoff exponencial). Al agotar los reintentos,
 *   el framework lanza AmqpRejectAndDontRequeueException → RabbitMQ enruta el mensaje
 *   al Dead Letter Exchange ({@code dynamic.dlx.exchange}) → cola {@code dynamic.records.dlq}.
 *
 * Idempotencia: el {@code id} del documento ES es el UUID del registro en PostgreSQL,
 * por lo que reenvíos del mismo evento sobreescriben el mismo documento.
 */
@Component
@ConditionalOnProperty(
    name = "app.elasticsearch.indexing.enabled",
    havingValue = "true",
    matchIfMissing = true
)
@RequiredArgsConstructor
@Slf4j
public class DynamicRecordIndexer {

    private final DynamicRecordElasticRepository elasticRepository;

    @RabbitListener(queues = "${app.rabbitmq.queue.dynamic-updates}")
    public void handleRecordCreated(DynamicRecordMessage message) {
        DynamicRecordDocument doc = DynamicRecordDocument.builder()
            .id(message.recordId().toString())
            .entityName(message.entityName())
            .coreRecordId(message.coreRecordId() != null
                ? message.coreRecordId().toString()
                : null)
            .properties(message.properties())
            .indexedAt(Instant.now().toString())
            .build();

        try {
            elasticRepository.save(doc);
            log.debug("Indexed record id={}, entity={}", message.recordId(), message.entityName());
        } catch (Exception ex) {
            // Propagar para que Spring AMQP aplique retry + DLX al agotar intentos.
            log.warn("Indexing failed for record id={}, entity={}: {}",
                message.recordId(), message.entityName(), ex.getMessage());
            throw ex;
        }
    }
}
