package com.flexentia.dynamicmodel.infrastructure.persistence;

import com.flexentia.dynamicmodel.domain.model.EntityDefinition;
import com.flexentia.dynamicmodel.domain.repository.EntityDefinitionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class EntityDefinitionRepositoryAdapter implements EntityDefinitionRepository {

    private final EntityDefinitionJpaRepository jpa;

    @Override public EntityDefinition save(EntityDefinition entity)             { return jpa.save(entity); }
    @Override public Optional<EntityDefinition> findById(UUID id)               { return jpa.findById(id); }
    @Override public Optional<EntityDefinition> findByName(String name)         { return jpa.findByName(name); }
    @Override public List<EntityDefinition> findAll()                           { return jpa.findAll(); }
    @Override public boolean existsByName(String name)                          { return jpa.existsByName(name); }
}
