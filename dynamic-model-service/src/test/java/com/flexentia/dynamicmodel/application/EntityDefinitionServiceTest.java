package com.flexentia.dynamicmodel.application;

import com.flexentia.dynamicmodel.application.dto.AttributeDefinitionResponse;
import com.flexentia.dynamicmodel.application.dto.CreateAttributeRequest;
import com.flexentia.dynamicmodel.application.dto.CreateEntityRequest;
import com.flexentia.dynamicmodel.application.dto.EntityDefinitionResponse;
import com.flexentia.dynamicmodel.domain.exception.DuplicateEntityNameException;
import com.flexentia.dynamicmodel.domain.exception.EntityNotFoundException;
import com.flexentia.dynamicmodel.domain.model.AttributeDefinition;
import com.flexentia.dynamicmodel.domain.model.DataType;
import com.flexentia.dynamicmodel.domain.model.EntityDefinition;
import com.flexentia.dynamicmodel.domain.repository.AttributeDefinitionRepository;
import com.flexentia.dynamicmodel.domain.repository.EntityDefinitionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("EntityDefinitionService")
class EntityDefinitionServiceTest {

    @Mock private EntityDefinitionRepository entityRepo;
    @Mock private AttributeDefinitionRepository attrRepo;

    @InjectMocks private EntityDefinitionService service;

    // ── Helpers ──────────────────────────────────────────────────────────────

    private static EntityDefinition buildEntity(String name) {
        return EntityDefinition.builder().name(name).build();
    }

    // ── createEntity() ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("createEntity()")
    class CreateEntityTests {

        @Test
        @DisplayName("crea entidad cuando el nombre es único")
        void createEntity_success() {
            when(entityRepo.existsByName("sucursal")).thenReturn(false);
            when(entityRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            EntityDefinitionResponse response =
                service.createEntity(new CreateEntityRequest("sucursal"));

            assertThat(response.name()).isEqualTo("sucursal");
            verify(entityRepo).save(any(EntityDefinition.class));
        }

        @Test
        @DisplayName("lanza DuplicateEntityNameException si el nombre ya existe")
        void createEntity_duplicateName_throws() {
            when(entityRepo.existsByName("sucursal")).thenReturn(true);

            assertThatThrownBy(() -> service.createEntity(new CreateEntityRequest("sucursal")))
                .isInstanceOf(DuplicateEntityNameException.class)
                .hasMessageContaining("sucursal");

            verify(entityRepo, never()).save(any());
        }
    }

    // ── addAttribute() ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("addAttribute()")
    class AddAttributeTests {

        @Test
        @DisplayName("añade atributo requerido a entidad existente")
        void addAttribute_success() {
            UUID entityId = UUID.randomUUID();
            EntityDefinition entity = buildEntity("sucursal");
            AttributeDefinition attr = AttributeDefinition.builder()
                .entityDefinition(entity)
                .attributeName("direccion")
                .dataType(DataType.STRING)
                .required(true)
                .build();

            when(entityRepo.findById(entityId)).thenReturn(Optional.of(entity));
            when(attrRepo.save(any())).thenReturn(attr);

            AttributeDefinitionResponse response = service.addAttribute(entityId,
                new CreateAttributeRequest("direccion", DataType.STRING, true));

            assertThat(response.attributeName()).isEqualTo("direccion");
            assertThat(response.dataType()).isEqualTo(DataType.STRING);
            assertThat(response.required()).isTrue();
        }

        @Test
        @DisplayName("lanza EntityNotFoundException si la entidad no existe")
        void addAttribute_entityNotFound_throws() {
            UUID entityId = UUID.randomUUID();
            when(entityRepo.findById(entityId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.addAttribute(entityId,
                new CreateAttributeRequest("campo", DataType.NUMBER, false)))
                .isInstanceOf(EntityNotFoundException.class);

            verify(attrRepo, never()).save(any());
        }
    }
}
