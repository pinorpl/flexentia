package com.flexentia.dynamicmodel.domain.repository;

import com.flexentia.dynamicmodel.domain.model.AttributeDefinition;

import java.util.List;
import java.util.UUID;

/** Puerto de dominio para persistencia de definiciones de atributos. */
public interface AttributeDefinitionRepository {

    AttributeDefinition save(AttributeDefinition attribute);

    List<AttributeDefinition> findByEntityDefinitionId(UUID entityId);
}
