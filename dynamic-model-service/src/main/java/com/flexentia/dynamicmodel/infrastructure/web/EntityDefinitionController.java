package com.flexentia.dynamicmodel.infrastructure.web;

import com.flexentia.dynamicmodel.application.EntityDefinitionService;
import com.flexentia.dynamicmodel.application.dto.AttributeDefinitionResponse;
import com.flexentia.dynamicmodel.application.dto.CreateAttributeRequest;
import com.flexentia.dynamicmodel.application.dto.CreateEntityRequest;
import com.flexentia.dynamicmodel.application.dto.EntityDefinitionResponse;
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
 * API REST para gestión de definiciones de entidades y sus atributos.
 *
 * Rutas (solo ADMIN puede escribir; cualquier usuario autenticado puede leer):
 *   POST /api/v1/dynamic/entities              → crear entidad
 *   GET  /api/v1/dynamic/entities              → listar entidades
 *   GET  /api/v1/dynamic/entities/{id}         → obtener entidad
 *   POST /api/v1/dynamic/entities/{id}/attributes → añadir atributo
 */
@Tag(name = "Entities", description = "Definición de entidades dinámicas y sus atributos. POST requiere rol ADMIN.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/dynamic/entities")
@RequiredArgsConstructor
public class EntityDefinitionController {

    private final EntityDefinitionService service;

    @PostMapping
    public ResponseEntity<EntityDefinitionResponse> create(
            @Valid @RequestBody CreateEntityRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createEntity(request));
    }

    @GetMapping
    public ResponseEntity<List<EntityDefinitionResponse>> findAll() {
        return ResponseEntity.ok(service.findAll());
    }

    @GetMapping("/{entityId}")
    public ResponseEntity<EntityDefinitionResponse> findById(@PathVariable UUID entityId) {
        return ResponseEntity.ok(service.findById(entityId));
    }

    @PostMapping("/{entityId}/attributes")
    public ResponseEntity<AttributeDefinitionResponse> addAttribute(
            @PathVariable UUID entityId,
            @Valid @RequestBody CreateAttributeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(service.addAttribute(entityId, request));
    }
}
