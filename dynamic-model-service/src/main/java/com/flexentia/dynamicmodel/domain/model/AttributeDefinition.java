package com.flexentia.dynamicmodel.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Definición de un atributo dentro de una {@link EntityDefinition}.
 * Almacenada en {@code dynamic_model.attribute_definition}.
 *
 * La restricción {@code uq_entity_attribute} garantiza que no existan
 * dos atributos con el mismo nombre dentro de la misma entidad.
 */
@Entity
@Table(
    name   = "attribute_definition",
    schema = "dynamic_model",
    uniqueConstraints = @UniqueConstraint(
        name        = "uq_entity_attribute",
        columnNames = {"entity_id", "attribute_name"}
    )
)
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@EqualsAndHashCode(of = "id")
public class AttributeDefinition {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "entity_id", nullable = false)
    private EntityDefinition entityDefinition;

    @Column(name = "attribute_name", nullable = false, length = 100)
    private String attributeName;

    @Enumerated(EnumType.STRING)
    @Column(name = "data_type", nullable = false, length = 20)
    private DataType dataType;

    @Column(nullable = false)
    private boolean required;
}
