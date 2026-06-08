package com.flexentia.dynamicmodel.infrastructure.persistence;

import com.flexentia.dynamicmodel.domain.model.AttributeDefinition;
import com.flexentia.dynamicmodel.domain.repository.AttributeDefinitionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class AttributeDefinitionRepositoryAdapter implements AttributeDefinitionRepository {

    private final AttributeDefinitionJpaRepository jpa;

    @Override public AttributeDefinition save(AttributeDefinition attr)               { return jpa.save(attr); }
    @Override public List<AttributeDefinition> findByEntityDefinitionId(UUID entityId) { return jpa.findByEntityDefinitionId(entityId); }
}
