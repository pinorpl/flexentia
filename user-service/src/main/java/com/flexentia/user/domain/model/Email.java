package com.flexentia.user.domain.model;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Value Object: Email.
 *
 * Reglas de dominio:
 * - No puede ser nulo ni vacío.
 * - Debe cumplir el patrón RFC-5321 simplificado.
 * - Se normaliza a minúsculas para comparaciones case-insensitive.
 *
 * Los records de Java son inmutables por defecto: ideales para value objects.
 */
public record Email(String value) {

    // Patrón simplificado; para validación estricta usar una librería dedicada.
    private static final Pattern PATTERN = Pattern.compile(
        "^[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}$"
    );

    /** Constructor compacto: valida al momento de creación (fail-fast). */
    public Email {
        Objects.requireNonNull(value, "Email cannot be null");
        String normalized = value.strip().toLowerCase();
        if (normalized.isBlank() || !PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid email format: " + value);
        }
        value = normalized;
    }

    @Override
    public String toString() {
        return value;
    }
}
