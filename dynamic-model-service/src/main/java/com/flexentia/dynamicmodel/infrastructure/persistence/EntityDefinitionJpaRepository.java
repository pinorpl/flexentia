package com.flexentia.dynamicmodel.infrastructure.persistence;

import com.flexentia.dynamicmodel.domain.model.EntityDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** Spring Data JPA — package-private, solo visible para el adaptador. */
interface EntityDefinitionJpaRepository extends JpaRepository<EntityDefinition, UUID> {

    Optional<EntityDefinition> findByName(String name);

    boolean existsByName(String name);
}
