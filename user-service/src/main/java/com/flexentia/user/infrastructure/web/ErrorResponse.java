package com.flexentia.user.infrastructure.web;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * DTO de error estandarizado para todas las respuestas de error de la API.
 * Sigue el formato RFC 7807 (Problem Details) simplificado.
 *
 * @param status  Código HTTP.
 * @param error   Nombre corto del error.
 * @param message Descripción legible por humanos.
 * @param details Lista de errores de campo (solo en errores de validación).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
    int status,
    String error,
    String message,
    Instant timestamp,
    List<FieldError> details
) {
    /** Constructor sin details (errores no relacionados con campos). */
    public ErrorResponse(int status, String error, String message) {
        this(status, error, message, Instant.now(), null);
    }

    /** Error de campo individual (para MethodArgumentNotValidException). */
    public record FieldError(String field, String message) {}
}
