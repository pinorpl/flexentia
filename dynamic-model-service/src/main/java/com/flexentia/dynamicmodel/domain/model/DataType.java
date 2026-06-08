package com.flexentia.dynamicmodel.domain.model;

/**
 * Tipos de dato soportados para atributos de entidades dinámicas.
 *
 * La validación de tipo se realiza sobre los valores del JSONB {@code properties}
 * del registro. Jackson deserializa JSON a tipos Java nativos, por lo que la
 * comprobación es directa: Number, String, Boolean.
 */
public enum DataType {

    STRING {
        @Override public boolean isValidValue(Object value) { return value instanceof String; }
    },
    NUMBER {
        @Override public boolean isValidValue(Object value) { return value instanceof Number; }
    },
    BOOLEAN {
        @Override public boolean isValidValue(Object value) { return value instanceof Boolean; }
    },
    DATE {
        // Almacenado como ISO-8601 string (p.ej. "2024-12-31")
        @Override public boolean isValidValue(Object value) { return value instanceof String; }
    };

    /** @return true si el valor del mapa JSONB es compatible con este tipo. */
    public abstract boolean isValidValue(Object value);
}
