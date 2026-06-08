package com.flexentia.dynamicmodel.infrastructure.messaging;

import com.flexentia.dynamicmodel.infrastructure.elasticsearch.DynamicRecordDocument;
import com.flexentia.dynamicmodel.infrastructure.elasticsearch.DynamicRecordElasticRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("DynamicRecordIndexer")
class DynamicRecordIndexerTest {

    @Mock
    private DynamicRecordElasticRepository elasticRepository;

    @InjectMocks
    private DynamicRecordIndexer indexer;

    @Test
    @DisplayName("guarda el documento con los campos del mensaje")
    void handleRecordCreated_savesDocument() {
        UUID recordId = UUID.randomUUID();
        DynamicRecordMessage message = new DynamicRecordMessage(
            recordId,
            "sucursal",
            Map.of("direccion", "Calle Falsa 123"),
            null
        );

        indexer.handleRecordCreated(message);

        verify(elasticRepository).save(argThat(doc ->
            doc.getId().equals(recordId.toString())
            && "sucursal".equals(doc.getEntityName())
            && doc.getCoreRecordId() == null
            && "Calle Falsa 123".equals(doc.getProperties().get("direccion"))
            && doc.getIndexedAt() != null
        ));
    }

    @Test
    @DisplayName("mapea coreRecordId a String cuando no es null")
    void handleRecordCreated_withCoreRecordId_savesStringId() {
        UUID recordId = UUID.randomUUID();
        UUID coreId = UUID.randomUUID();
        DynamicRecordMessage message = new DynamicRecordMessage(
            recordId, "producto", Map.of("precio", 99), coreId
        );

        indexer.handleRecordCreated(message);

        verify(elasticRepository).save(argThat(doc ->
            coreId.toString().equals(doc.getCoreRecordId())
        ));
    }

    @Test
    @DisplayName("propaga excepción del repositorio — Spring AMQP reintentará y enviará al DLX")
    void handleRecordCreated_repositoryThrows_propagates() {
        DynamicRecordMessage message = new DynamicRecordMessage(
            UUID.randomUUID(), "entity", Map.of(), null
        );
        doThrow(new RuntimeException("ES down")).when(elasticRepository)
            .save(any(DynamicRecordDocument.class));

        // Debe propagarse para que el mecanismo de retry + DLX de Spring AMQP actúe
        assertThatThrownBy(() -> indexer.handleRecordCreated(message))
            .isInstanceOf(RuntimeException.class)
            .hasMessage("ES down");
    }
}
