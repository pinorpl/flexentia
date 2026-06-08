package com.flexentia.dynamicmodel.infrastructure.messaging;

import java.util.Map;
import java.util.UUID;

/**
 * DTO de transporte para el mensaje AMQP de creación de registro dinámico.
 *
 * Desacoplado de {@link com.flexentia.dynamicmodel.application.event.RecordCreatedEvent}
 * para aislar la capa de mensajería del dominio de aplicación.
 * Los nombres de campo coinciden con los del JSON publicado por RecordEventPublisher,
 * por lo que Jackson los mapea correctamente con TypePrecedence.INFERRED.
 */
public record DynamicRecordMessage(
    UUID                recordId,
    String              entityName,
    Map<String, Object> properties,
    UUID                coreRecordId
) {}
