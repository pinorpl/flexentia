package com.flexentia.dynamicmodel.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Registro dinámico: instancia concreta de un tipo de {@link EntityDefinition}.
 * Almacenado en {@code dynamic_model.dynamic_record}.
 *
 * {@code properties} es un campo JSONB que contiene los valores de los atributos
 * definidos en {@link AttributeDefinition}, más cualquier metadato adicional.
 * Se mapea sin librerías externas usando la anotación nativa de Hibernate 6.
 *
 * {@code coreRecordId} permite enlazar opcionalmente este registro dinámico
 * con una entidad de otro microservicio (p.ej. un usuario de user-service).
 */
@Entity
@Table(name = "dynamic_record", schema = "dynamic_model")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@EqualsAndHashCode(of = "id")
public class DynamicRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "entity_id", nullable = false)
    private EntityDefinition entityDefinition;

    @Column(name = "core_record_id")
    private UUID coreRecordId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private Map<String, Object> properties = new HashMap<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
