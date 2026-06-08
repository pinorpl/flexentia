package com.flexentia.dynamicmodel.infrastructure.persistence;

import com.flexentia.dynamicmodel.domain.model.AttributeDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Spring Data JPA — package-private, solo visible para el adaptador. */
interface AttributeDefinitionJpaRepository extends JpaRepository<AttributeDefinition, UUID> {

    List<AttributeDefinition> findByEntityDefinitionId(UUID entityId);
}
