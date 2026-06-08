package com.flexentia.dynamicmodel.application;

import com.flexentia.dynamicmodel.application.dto.CreateRecordRequest;
import com.flexentia.dynamicmodel.application.dto.DynamicRecordResponse;
import com.flexentia.dynamicmodel.domain.exception.AttributeValidationException;
import com.flexentia.dynamicmodel.domain.exception.EntityNotFoundException;
import com.flexentia.dynamicmodel.domain.model.AttributeDefinition;
import com.flexentia.dynamicmodel.domain.model.DataType;
import com.flexentia.dynamicmodel.domain.model.DynamicRecord;
import com.flexentia.dynamicmodel.domain.model.EntityDefinition;
import com.flexentia.dynamicmodel.domain.repository.AttributeDefinitionRepository;
import com.flexentia.dynamicmodel.domain.repository.DynamicRecordRepository;
import com.flexentia.dynamicmodel.domain.repository.EntityDefinitionRepository;
import com.flexentia.dynamicmodel.infrastructure.messaging.RecordEventPublisher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("DynamicRecordService")
class DynamicRecordServiceTest {

    @Mock private EntityDefinitionRepository entityRepo;
    @Mock private AttributeDefinitionRepository attrRepo;
    @Mock private DynamicRecordRepository recordRepo;
    @Mock private RecordEventPublisher eventPublisher;

    @InjectMocks private DynamicRecordService service;

    // ── Helpers ──────────────────────────────────────────────────────────────

    private EntityDefinition buildEntity(String name) {
        return EntityDefinition.builder().name(name).build();
    }

    private AttributeDefinition buildAttr(EntityDefinition entity, String name,
                                          DataType type, boolean required) {
        return AttributeDefinition.builder()
            .entityDefinition(entity)
            .attributeName(name)
            .dataType(type)
            .required(required)
            .build();
    }

    // ── createRecord() ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("createRecord()")
    class CreateRecordTests {

        @Test
        @DisplayName("crea registro con propiedades válidas y publica evento")
        void createRecord_success() {
            EntityDefinition entity = buildEntity("sucursal");
            AttributeDefinition attr = buildAttr(entity, "direccion", DataType.STRING, true);

            when(entityRepo.findByName("sucursal")).thenReturn(Optional.of(entity));
            when(attrRepo.findByEntityDefinitionId(any())).thenReturn(List.of(attr));
            when(recordRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            Map<String, Object> props = Map.of("direccion", "Calle Falsa 123");
            DynamicRecordResponse response = service.createRecord("sucursal",
                new CreateRecordRequest(null, new HashMap<>(props)));

            assertThat(response.entityName()).isEqualTo("sucursal");
            assertThat(response.properties()).containsEntry("direccion", "Calle Falsa 123");
            verify(eventPublisher).publishRecordCreated(any());
        }

        @Test
        @DisplayName("lanza AttributeValidationException cuando falta campo required")
        void createRecord_missingRequired_throws() {
            EntityDefinition entity = buildEntity("sucursal");
            AttributeDefinition required = buildAttr(entity, "nombre", DataType.STRING, true);

            when(entityRepo.findByName("sucursal")).thenReturn(Optional.of(entity));
            when(attrRepo.findByEntityDefinitionId(any())).thenReturn(List.of(required));

            assertThatThrownBy(() -> service.createRecord("sucursal",
                new CreateRecordRequest(null, new HashMap<>())))
                .isInstanceOf(AttributeValidationException.class)
                .hasMessageContaining("nombre");

            verify(recordRepo, never()).save(any());
            verify(eventPublisher, never()).publishRecordCreated(any());
        }

        @Test
        @DisplayName("lanza AttributeValidationException cuando el tipo es incorrecto")
        void createRecord_invalidType_throws() {
            EntityDefinition entity = buildEntity("producto");
            AttributeDefinition attr = buildAttr(entity, "precio", DataType.NUMBER, true);

            when(entityRepo.findByName("producto")).thenReturn(Optional.of(entity));
            when(attrRepo.findByEntityDefinitionId(any())).thenReturn(List.of(attr));

            // "precio" debería ser Number, pero mandamos String
            Map<String, Object> badProps = new HashMap<>();
            badProps.put("precio", "no-es-numero");

            assertThatThrownBy(() -> service.createRecord("producto",
                new CreateRecordRequest(null, badProps)))
                .isInstanceOf(AttributeValidationException.class)
                .hasMessageContaining("precio")
                .hasMessageContaining("NUMBER");

            verify(recordRepo, never()).save(any());
        }

        @Test
        @DisplayName("lanza EntityNotFoundException si la entidad no existe")
        void createRecord_entityNotFound_throws() {
            when(entityRepo.findByName("inexistente")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.createRecord("inexistente",
                new CreateRecordRequest(null, Map.of())))
                .isInstanceOf(EntityNotFoundException.class);

            verify(recordRepo, never()).save(any());
        }

        @Test
        @DisplayName("acepta registro con atributo no requerido ausente")
        void createRecord_optionalAttributeAbsent_success() {
            EntityDefinition entity = buildEntity("evento");
            AttributeDefinition optional = buildAttr(entity, "descripcion", DataType.STRING, false);

            when(entityRepo.findByName("evento")).thenReturn(Optional.of(entity));
            when(attrRepo.findByEntityDefinitionId(any())).thenReturn(List.of(optional));
            when(recordRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            // properties vacías: el atributo no requerido puede estar ausente
            DynamicRecord savedRecord = DynamicRecord.builder()
                .entityDefinition(entity)
                .properties(new HashMap<>())
                .build();
            when(recordRepo.save(any())).thenReturn(savedRecord);

            DynamicRecordResponse response = service.createRecord("evento",
                new CreateRecordRequest(null, new HashMap<>()));

            assertThat(response).isNotNull();
            verify(eventPublisher).publishRecordCreated(any());
        }
    }
}
