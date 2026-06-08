package com.flexentia.user.domain.model;

import java.util.Objects;

/**
 * Value Object: Password (contraseña en texto plano, antes de hashear).
 *
 * Reglas de dominio:
 * - Mínimo 8 caracteres.
 * - Al menos una letra y un dígito.
 *
 * IMPORTANTE: Este objeto solo existe mientras se procesa el registro/login.
 * Nunca se persiste ni se loguea. El hash BCrypt vive en la entidad User.
 */
public record Password(String rawValue) {

    public Password {
        Objects.requireNonNull(rawValue, "Password cannot be null");
        if (rawValue.length() < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters");
        }
        if (!rawValue.chars().anyMatch(Character::isLetter)) {
            throw new IllegalArgumentException("Password must contain at least one letter");
        }
        if (!rawValue.chars().anyMatch(Character::isDigit)) {
            throw new IllegalArgumentException("Password must contain at least one digit");
        }
    }

    /** Evitar que el valor aparezca accidentalmente en logs. */
    @Override
    public String toString() {
        return "[PROTECTED]";
    }
}
