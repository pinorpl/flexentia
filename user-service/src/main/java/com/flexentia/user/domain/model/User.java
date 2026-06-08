package com.flexentia.user.domain.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Entidad raíz del agregado de usuario.
 *
 * Decisiones de diseño:
 * - JPA con acceso a nivel de campo (anotaciones en fields, no en getters):
 *   Hibernate no necesita setters → mejora encapsulación.
 * - JSONB (properties): campo extensible para integrarse con dynamic-model-service.
 *   Permite añadir metadatos sin alterar el schema relacional.
 * - EqualsAndHashCode basado en id: correcto para entidades JPA (no usar @Data).
 */
@Entity
@Table(
    name = "users",
    schema = "user_service",
    uniqueConstraints = {
        @UniqueConstraint(name = "uq_users_username", columnNames = "username"),
        @UniqueConstraint(name = "uq_users_email",    columnNames = "email")
    }
)
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)  // JPA requiere constructor sin args
@AllArgsConstructor(access = AccessLevel.PRIVATE)   // solo el builder lo usa
@EqualsAndHashCode(of = "id")
@ToString(exclude = "passwordHash")                 // nunca loguear el hash
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @Column(nullable = false, length = 50)
    private String username;

    @Column(nullable = false, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    /** Establecido automáticamente por Hibernate al persistir por primera vez. */
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * Roles del usuario almacenados como JSONB array de strings.
     * Ejemplo: ["USER", "ADMIN"]
     * Estos roles se incluyen como claim "roles" en el JWT para que los servicios
     * downstream (dynamic-model-service) puedan aplicar autorización sin re-validar.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private List<String> roles = List.of("USER", "ADMIN");

    /**
     * Metadatos dinámicos almacenados como JSONB en PostgreSQL.
     * Hibernate 6+ serializa/deserializa Map<String,Object> ↔ JSONB usando Jackson.
     * No requiere librería externa: el soporte está integrado en Hibernate 6.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> properties;
}
