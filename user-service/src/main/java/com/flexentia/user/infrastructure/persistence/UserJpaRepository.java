package com.flexentia.user.infrastructure.persistence;

import com.flexentia.user.domain.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Repositorio Spring Data JPA (adaptador de infraestructura).
 * Package-private: solo accesible desde este paquete (UserRepositoryAdapter).
 * El resto de la aplicación usa el puerto de dominio (UserRepository).
 */
interface UserJpaRepository extends JpaRepository<User, UUID> {

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);
}
