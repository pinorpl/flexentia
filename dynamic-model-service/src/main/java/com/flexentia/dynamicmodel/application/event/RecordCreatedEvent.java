package com.flexentia.dynamicmodel.application.event;

import java.util.Map;
import java.util.UUID;

/**
 * Evento publicado en RabbitMQ cuando se crea un registro dinámico.
 * Exchange: {@code dynamic.updates}, routing key: {@code dynamic.record.created}.
 *
 * El consumidor (futuro servicio de Elasticsearch) indexa este evento.
 */
public record RecordCreatedEvent(
    UUID                recordId,
    String              entityName,
    Map<String, Object> properties,
    UUID                coreRecordId
) {}
