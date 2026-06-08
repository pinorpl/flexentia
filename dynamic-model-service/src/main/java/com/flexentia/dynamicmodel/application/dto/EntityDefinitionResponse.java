package com.flexentia.dynamicmodel.application.dto;

import com.flexentia.dynamicmodel.domain.model.EntityDefinition;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record EntityDefinitionResponse(
    UUID                           id,
    String                         name,
    OffsetDateTime                 createdAt,
    List<AttributeDefinitionResponse> attributes
) {
    public static EntityDefinitionResponse from(EntityDefinition e) {
        List<AttributeDefinitionResponse> attrs = e.getAttributes().stream()
            .map(AttributeDefinitionResponse::from)
            .toList();
        return new EntityDefinitionResponse(e.getId(), e.getName(), e.getCreatedAt(), attrs);
    }
}
