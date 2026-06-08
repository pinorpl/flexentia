package com.flexentia.dynamicmodel.infrastructure.messaging;

import com.flexentia.dynamicmodel.application.event.RecordCreatedEvent;
import com.flexentia.dynamicmodel.infrastructure.config.RabbitMQConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Publica eventos de dominio en RabbitMQ.
 *
 * Estrategia de fallo: best-effort. Si el broker no está disponible,
 * se registra el error pero NO se lanza excepción para no revertir
 * la transacción de escritura en PostgreSQL.
 *
 * Para garantías de entrega exacta se debería implementar el patrón
 * outbox (tabla de eventos + scheduler de reenvío) en una iteración futura.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RecordEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    public void publishRecordCreated(RecordCreatedEvent event) {
        try {
            rabbitTemplate.convertAndSend(
                RabbitMQConfig.EXCHANGE_NAME,
                RabbitMQConfig.ROUTING_KEY_RECORD_CREATED,
                event
            );
            log.debug("Published record.created for record={}, entity={}",
                event.recordId(), event.entityName());
        } catch (Exception ex) {
            // No propagamos para no revertir la transacción de BD
            log.error("Failed to publish record.created event for record={}: {}",
                event.recordId(), ex.getMessage());
        }
    }
}
