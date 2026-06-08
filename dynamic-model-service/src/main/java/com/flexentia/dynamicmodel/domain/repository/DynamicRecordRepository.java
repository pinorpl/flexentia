package com.flexentia.dynamicmodel.domain.repository;

import com.flexentia.dynamicmodel.domain.model.DynamicRecord;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Puerto de dominio para persistencia de registros dinámicos. */
public interface DynamicRecordRepository {

    DynamicRecord save(DynamicRecord record);

    Optional<DynamicRecord> findById(UUID id);

    List<DynamicRecord> findByEntityDefinitionId(UUID entityId);
}
