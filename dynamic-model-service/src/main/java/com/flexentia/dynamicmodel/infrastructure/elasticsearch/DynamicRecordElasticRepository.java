package com.flexentia.dynamicmodel.infrastructure.elasticsearch;

import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;

import java.util.List;

/**
 * Repositorio Spring Data Elasticsearch para {@link DynamicRecordDocument}.
 *
 * Se usa solo para escritura (indexación desde el consumidor RabbitMQ)
 * y para consultas de soporte en tests.
 * Las búsquedas avanzadas se añadirán en iteraciones futuras usando
 * {@code ElasticsearchOperations} con queries nativas.
 */
public interface DynamicRecordElasticRepository
    extends ElasticsearchRepository<DynamicRecordDocument, String> {

    /** Devuelve todos los documentos de una entidad. Útil para tests. */
    List<DynamicRecordDocument> findByEntityName(String entityName);
}
