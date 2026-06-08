package com.flexentia.dynamicmodel.application.dto;

import jakarta.validation.constraints.NotNull;

import java.util.Map;
import java.util.UUID;

public record CreateRecordRequest(
    UUID coreRecordId,   // opcional: vincula con una entidad de otro microservicio

    @NotNull(message = "properties must not be null (use {} for empty)")
    Map<String, Object> properties
) {}
