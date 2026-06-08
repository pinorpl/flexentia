package com.flexentia.dynamicmodel.domain.repository;

import com.flexentia.dynamicmodel.domain.model.EntityDefinition;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Puerto de dominio para persistencia de definiciones de entidades. */
public interface EntityDefinitionRepository {

    EntityDefinition save(EntityDefinition entity);

    Optional<EntityDefinition> findById(UUID id);

    Optional<EntityDefinition> findByName(String name);

    List<EntityDefinition> findAll();

    boolean existsByName(String name);
}
