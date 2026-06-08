package com.flexentia.dynamicmodel.application.dto;

import com.flexentia.dynamicmodel.domain.model.DataType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateAttributeRequest(
    @NotBlank(message = "attributeName is required")
    @Size(max = 100, message = "attributeName must not exceed 100 characters")
    String attributeName,

    @NotNull(message = "dataType is required (STRING | NUMBER | BOOLEAN | DATE)")
    DataType dataType,

    boolean required
) {}
