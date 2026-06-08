package com.flexentia.dynamicmodel.infrastructure.elasticsearch;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

import java.util.Map;

/**
 * Documento Elasticsearch que representa un registro dinámico indexado.
 *
 * Índice: {@code dynamic_records}.
 *
 * La fuente de verdad es siempre PostgreSQL ({@code dynamic_model.dynamic_record}).
 * Este índice es una proyección de lectura eventual para búsquedas full-text.
 *
 * El campo {@code properties} usa mapeo dinámico de Elasticsearch para acomodar
 * atributos arbitrarios sin necesidad de migraciones de schema en el índice.
 */
@Document(indexName = "dynamic_records")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DynamicRecordDocument {

    /** UUID del DynamicRecord en PostgreSQL. Usado como _id del documento. */
    @Id
    private String id;

    /** Nombre de la entidad dinámica (ej. "sucursal", "producto"). */
    @Field(type = FieldType.Keyword)
    private String entityName;

    /** UUID del registro en el user-service. Puede ser null. */
    @Field(type = FieldType.Keyword)
    private String coreRecordId;

    /**
     * Atributos dinámicos del registro (mapeo automático por Elasticsearch).
     * Las claves y tipos dependen de los AttributeDefinition de la entidad.
     */
    private Map<String, Object> properties;

    /** Timestamp ISO-8601 del momento en que se indexó el documento. */
    @Field(type = FieldType.Keyword)
    private String indexedAt;
}
