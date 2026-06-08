package com.flexentia.dynamicmodel.application.dto;

import com.flexentia.dynamicmodel.domain.model.DynamicRecord;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record DynamicRecordResponse(
    UUID                id,
    UUID                entityId,
    String              entityName,
    UUID                coreRecordId,
    Map<String, Object> properties,
    OffsetDateTime      createdAt
) {
    public static DynamicRecordResponse from(DynamicRecord r) {
        return new DynamicRecordResponse(
            r.getId(),
            r.getEntityDefinition().getId(),
            r.getEntityDefinition().getName(),
            r.getCoreRecordId(),
            r.getProperties(),
            r.getCreatedAt()
        );
    }
}
