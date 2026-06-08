package com.flexentia.dynamicmodel.infrastructure.persistence;

import com.flexentia.dynamicmodel.domain.model.DynamicRecord;
import com.flexentia.dynamicmodel.domain.repository.DynamicRecordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class DynamicRecordRepositoryAdapter implements DynamicRecordRepository {

    private final DynamicRecordJpaRepository jpa;

    @Override public DynamicRecord save(DynamicRecord record)                          { return jpa.save(record); }
    @Override public Optional<DynamicRecord> findById(UUID id)                         { return jpa.findById(id); }
    @Override public List<DynamicRecord> findByEntityDefinitionId(UUID entityId)       { return jpa.findByEntityDefinitionId(entityId); }
}
