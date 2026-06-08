package com.flexentia.dynamicmodel.infrastructure.web;

import com.flexentia.dynamicmodel.application.DynamicRecordService;
import com.flexentia.dynamicmodel.application.dto.CreateRecordRequest;
import com.flexentia.dynamicmodel.application.dto.DynamicRecordResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * API REST para gestión de registros dinámicos.
 *
 * Rutas:
 *   POST /api/v1/dynamic/records/{entityName}            → crear registro (ADMIN)
 *   GET  /api/v1/dynamic/records/{entityName}            → listar registros (autenticado)
 *   GET  /api/v1/dynamic/records/{entityName}/{recordId} → obtener registro (autenticado)
 */
@Tag(name = "Records", description = "Registros dinámicos por entidad. POST requiere rol ADMIN; GET requiere usuario autenticado.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/dynamic/records")
@RequiredArgsConstructor
public class DynamicRecordController {

    private final DynamicRecordService service;

    @PostMapping("/{entityName}")
    public ResponseEntity<DynamicRecordResponse> create(
            @PathVariable String entityName,
            @Valid @RequestBody CreateRecordRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(service.createRecord(entityName, request));
    }

    @GetMapping("/{entityName}")
    public ResponseEntity<List<DynamicRecordResponse>> findAll(@PathVariable String entityName) {
        return ResponseEntity.ok(service.findByEntityName(entityName));
    }

    @GetMapping("/{entityName}/{recordId}")
    public ResponseEntity<DynamicRecordResponse> findById(
            @PathVariable String entityName,
            @PathVariable UUID recordId) {
        return ResponseEntity.ok(service.findById(entityName, recordId));
    }
}
