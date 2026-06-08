package com.flexentia.dynamicmodel.infrastructure.persistence;

import com.flexentia.dynamicmodel.domain.model.DynamicRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Spring Data JPA — package-private, solo visible para el adaptador. */
interface DynamicRecordJpaRepository extends JpaRepository<DynamicRecord, UUID> {

    List<DynamicRecord> findByEntityDefinitionId(UUID entityId);
}
