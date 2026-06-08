package com.flexentia.dynamicmodel.application;

import com.flexentia.dynamicmodel.application.dto.CreateRecordRequest;
import com.flexentia.dynamicmodel.application.dto.DynamicRecordResponse;
import com.flexentia.dynamicmodel.application.event.RecordCreatedEvent;
import com.flexentia.dynamicmodel.domain.exception.AttributeValidationException;
import com.flexentia.dynamicmodel.domain.exception.EntityNotFoundException;
import com.flexentia.dynamicmodel.domain.model.AttributeDefinition;
import com.flexentia.dynamicmodel.domain.model.DynamicRecord;
import com.flexentia.dynamicmodel.domain.model.EntityDefinition;
import com.flexentia.dynamicmodel.domain.repository.AttributeDefinitionRepository;
import com.flexentia.dynamicmodel.domain.repository.DynamicRecordRepository;
import com.flexentia.dynamicmodel.domain.repository.EntityDefinitionRepository;
import com.flexentia.dynamicmodel.infrastructure.messaging.RecordEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Casos de uso para creación y consulta de registros dinámicos.
 *
 * Flujo de creación:
 *   1. Buscar EntityDefinition por nombre.
 *   2. Obtener sus AttributeDefinitions.
 *   3. Validar presencia de atributos obligatorios y tipos de dato.
 *   4. Persistir el DynamicRecord.
 *   5. Publicar RecordCreatedEvent en RabbitMQ (best-effort, no bloquea si falla).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DynamicRecordService {

    private final EntityDefinitionRepository entityRepo;
    private final AttributeDefinitionRepository attrRepo;
    private final DynamicRecordRepository recordRepo;
    private final RecordEventPublisher eventPublisher;

    @Transactional
    public DynamicRecordResponse createRecord(String entityName, CreateRecordRequest request) {
        EntityDefinition entity = entityRepo.findByName(entityName)
            .orElseThrow(() -> new EntityNotFoundException(entityName));

        List<AttributeDefinition> attrs = attrRepo.findByEntityDefinitionId(entity.getId());
        validateProperties(attrs, request.properties());

        DynamicRecord record = recordRepo.save(
            DynamicRecord.builder()
                .entityDefinition(entity)
                .coreRecordId(request.coreRecordId())
                .properties(request.properties())
                .build()
        );
        log.debug("Created dynamic record: id={}, entity={}", record.getId(), entityName);

        eventPublisher.publishRecordCreated(new RecordCreatedEvent(
            record.getId(), entityName, record.getProperties(), record.getCoreRecordId()
        ));

        return DynamicRecordResponse.from(record);
    }

    @Transactional(readOnly = true)
    public List<DynamicRecordResponse> findByEntityName(String entityName) {
        EntityDefinition entity = entityRepo.findByName(entityName)
            .orElseThrow(() -> new EntityNotFoundException(entityName));
        return recordRepo.findByEntityDefinitionId(entity.getId()).stream()
            .map(DynamicRecordResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public DynamicRecordResponse findById(String entityName, UUID recordId) {
        EntityDefinition entity = entityRepo.findByName(entityName)
            .orElseThrow(() -> new EntityNotFoundException(entityName));
        DynamicRecord record = recordRepo.findById(recordId)
            .filter(r -> r.getEntityDefinition().getId().equals(entity.getId()))
            .orElseThrow(() -> new EntityNotFoundException(recordId));
        return DynamicRecordResponse.from(record);
    }

    // ── validación ────────────────────────────────────────────────────────────

    private void validateProperties(List<AttributeDefinition> attrs, Map<String, Object> props) {
        for (AttributeDefinition attr : attrs) {
            Object value = props.get(attr.getAttributeName());

            if (value == null) {
                if (attr.isRequired()) {
                    throw new AttributeValidationException(
                        "Required attribute missing: '" + attr.getAttributeName() + "'");
                }
                continue; // atributo no requerido y ausente → OK
            }

            if (!attr.getDataType().isValidValue(value)) {
                throw new AttributeValidationException(
                    "Invalid type for attribute '" + attr.getAttributeName() +
                    "': expected " + attr.getDataType() +
                    " but got " + value.getClass().getSimpleName());
            }
        }
    }
}
