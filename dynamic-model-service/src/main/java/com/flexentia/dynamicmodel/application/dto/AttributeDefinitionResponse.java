package com.flexentia.dynamicmodel.application.dto;

import com.flexentia.dynamicmodel.domain.model.AttributeDefinition;
import com.flexentia.dynamicmodel.domain.model.DataType;

import java.util.UUID;

public record AttributeDefinitionResponse(
    UUID     id,
    String   attributeName,
    DataType dataType,
    boolean  required
) {
    public static AttributeDefinitionResponse from(AttributeDefinition a) {
        return new AttributeDefinitionResponse(
            a.getId(), a.getAttributeName(), a.getDataType(), a.isRequired()
        );
    }
}
