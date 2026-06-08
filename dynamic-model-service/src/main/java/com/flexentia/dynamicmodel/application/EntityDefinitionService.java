package com.flexentia.dynamicmodel.application;

import com.flexentia.dynamicmodel.application.dto.AttributeDefinitionResponse;
import com.flexentia.dynamicmodel.application.dto.CreateAttributeRequest;
import com.flexentia.dynamicmodel.application.dto.CreateEntityRequest;
import com.flexentia.dynamicmodel.application.dto.EntityDefinitionResponse;
import com.flexentia.dynamicmodel.domain.exception.DuplicateEntityNameException;
import com.flexentia.dynamicmodel.domain.exception.EntityNotFoundException;
import com.flexentia.dynamicmodel.domain.model.AttributeDefinition;
import com.flexentia.dynamicmodel.domain.model.EntityDefinition;
import com.flexentia.dynamicmodel.domain.repository.AttributeDefinitionRepository;
import com.flexentia.dynamicmodel.domain.repository.EntityDefinitionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Casos de uso para gestión de definiciones de entidades y atributos.
 * Solo los usuarios con rol ADMIN pueden crear entidades/atributos
 * (el control de acceso se aplica en la capa web con Spring Security).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EntityDefinitionService {

    private final EntityDefinitionRepository entityRepo;
    private final AttributeDefinitionRepository attrRepo;

    // ── Entidades ─────────────────────────────────────────────────────────────

    @Transactional
    public EntityDefinitionResponse createEntity(CreateEntityRequest request) {
        if (entityRepo.existsByName(request.name())) {
            throw new DuplicateEntityNameException(request.name());
        }
        EntityDefinition saved = entityRepo.save(
            EntityDefinition.builder().name(request.name()).build()
        );
        log.debug("Created entity definition: id={}, name={}", saved.getId(), saved.getName());
        return EntityDefinitionResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<EntityDefinitionResponse> findAll() {
        return entityRepo.findAll().stream()
            .map(EntityDefinitionResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public EntityDefinitionResponse findById(UUID id) {
        return EntityDefinitionResponse.from(
            entityRepo.findById(id).orElseThrow(() -> new EntityNotFoundException(id))
        );
    }

    // ── Atributos ─────────────────────────────────────────────────────────────

    @Transactional
    public AttributeDefinitionResponse addAttribute(UUID entityId, CreateAttributeRequest request) {
        EntityDefinition entity = entityRepo.findById(entityId)
            .orElseThrow(() -> new EntityNotFoundException(entityId));

        AttributeDefinition saved = attrRepo.save(
            AttributeDefinition.builder()
                .entityDefinition(entity)
                .attributeName(request.attributeName())
                .dataType(request.dataType())
                .required(request.required())
                .build()
        );
        log.debug("Added attribute '{}' ({}) to entity '{}'",
            saved.getAttributeName(), saved.getDataType(), entity.getName());
        return AttributeDefinitionResponse.from(saved);
    }
}
