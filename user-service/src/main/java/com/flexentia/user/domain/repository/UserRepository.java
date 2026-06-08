package com.flexentia.user.domain.repository;

import com.flexentia.user.domain.model.User;

import java.util.Optional;
import java.util.UUID;

/**
 * Puerto de salida del dominio (hexagonal).
 *
 * Define el contrato de persistencia en términos del dominio, sin acoplamiento
 * a Spring Data ni a JPA. La implementación vive en la capa de infraestructura.
 */
public interface UserRepository {

    User save(User user);

    Optional<User> findById(UUID id);

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);
}
