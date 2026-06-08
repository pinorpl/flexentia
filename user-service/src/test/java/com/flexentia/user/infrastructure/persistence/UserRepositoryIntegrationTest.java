package com.flexentia.user.infrastructure.persistence;

import com.flexentia.user.domain.model.User;
import com.flexentia.user.domain.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;

/**
 * Test de integración del repositorio con PostgreSQL real (Testcontainers).
 *
 * Estrategia:
 * - @DataJpaTest: carga solo el slice JPA (entidades + repositorios). Rápido.
 * - @AutoConfigureTestDatabase(replace=NONE): usa Testcontainers en lugar de H2.
 * - @ServiceConnection: Spring Boot 3.1+ configura el datasource desde el container.
 * - FlywayAutoConfiguration: ejecuta las migraciones V1__ antes de los tests.
 * - @Import(UserRepositoryAdapter): carga el adaptador que implementa el puerto.
 *
 * Verifica: persistencia, unicidad, JSONB, consultas derivadas.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@ActiveProfiles("test")  // activa application-test.yml (excluye Rabbit, log detallado)
@Import(UserRepositoryAdapter.class)                        // adaptador del puerto de dominio
@ImportAutoConfiguration(FlywayAutoConfiguration.class)    // ejecuta migraciones antes de Hibernate validate
@DisplayName("UserRepository (integración con PostgreSQL)")
class UserRepositoryIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES =
        new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("cms_db")
            .withUsername("cms_user")
            .withPassword("test_secret");

    @Autowired
    private UserRepository userRepository;  // el puerto de dominio

    @Autowired
    private UserJpaRepository userJpaRepository;  // para setup/teardown y flush

    /** TestEntityManager proporcionado por @DataJpaTest: acceso al EntityManager de test. */
    @Autowired
    private TestEntityManager testEntityManager;

    @BeforeEach
    void cleanUp() {
        userJpaRepository.deleteAll();
    }

    // ── Helper ──────────────────────────────────────────────────────────────

    private User buildUser(String username, String email) {
        return User.builder()
            .username(username)
            .email(email)
            .passwordHash("$2a$12$hashedfakepassword")
            .properties(Map.of("role", "editor"))
            .build();
    }

    // ── Tests ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("save() persiste el usuario y asigna UUID automáticamente")
    void save_persistsUserWithGeneratedId() {
        User saved = userRepository.save(buildUser("alice", "alice@example.com"));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getUsername()).isEqualTo("alice");
        assertThat(saved.getEmail()).isEqualTo("alice@example.com");
        // createdAt se establece por @CreationTimestamp en el primer flush
        testEntityManager.flush();
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("findByUsername() devuelve usuario cuando existe")
    void findByUsername_returnsUser_whenExists() {
        userRepository.save(buildUser("bob", "bob@example.com"));

        Optional<User> found = userRepository.findByUsername("bob");

        assertThat(found).isPresent();
        assertThat(found.get().getEmail()).isEqualTo("bob@example.com");
    }

    @Test
    @DisplayName("findByUsername() devuelve Optional.empty() cuando no existe")
    void findByUsername_returnsEmpty_whenNotExists() {
        Optional<User> found = userRepository.findByUsername("nobody");
        assertThat(found).isEmpty();
    }

    @Test
    @DisplayName("findByEmail() devuelve usuario cuando existe")
    void findByEmail_returnsUser_whenExists() {
        userRepository.save(buildUser("carol", "carol@example.com"));

        Optional<User> found = userRepository.findByEmail("carol@example.com");

        assertThat(found).isPresent();
        assertThat(found.get().getUsername()).isEqualTo("carol");
    }

    @Test
    @DisplayName("existsByUsername() devuelve true cuando el username ya está registrado")
    void existsByUsername_returnsTrue_whenExists() {
        userRepository.save(buildUser("dave", "dave@example.com"));

        assertThat(userRepository.existsByUsername("dave")).isTrue();
        assertThat(userRepository.existsByUsername("nonexistent")).isFalse();
    }

    @Test
    @DisplayName("existsByEmail() devuelve true cuando el email ya está registrado")
    void existsByEmail_returnsTrue_whenExists() {
        userRepository.save(buildUser("eve", "eve@example.com"));

        assertThat(userRepository.existsByEmail("eve@example.com")).isTrue();
        assertThat(userRepository.existsByEmail("other@example.com")).isFalse();
    }

    @Test
    @DisplayName("save() falla con DataIntegrityViolationException si el username ya existe")
    void save_throwsException_whenDuplicateUsername() {
        userRepository.save(buildUser("frank", "frank@example.com"));

        // Segundo usuario con mismo username
        User duplicate = buildUser("frank", "frank2@example.com");

        assertThatThrownBy(() -> {
            userRepository.save(duplicate);
            userJpaRepository.flush();  // forzar flush para que se ejecute el INSERT
        }).isInstanceOf(Exception.class);  // DataIntegrityViolationException o similar
    }

    @Test
    @DisplayName("properties JSONB se persiste y recupera correctamente")
    void save_persistsJsonbProperties() {
        User user = User.builder()
            .username("grace")
            .email("grace@example.com")
            .passwordHash("$2a$12$hash")
            .properties(Map.of("theme", "dark", "locale", "es-ES"))
            .build();

        User saved = userRepository.save(user);
        testEntityManager.flush();
        testEntityManager.clear();  // evitar caché de primer nivel (L1)

        // Recargar desde BD
        User reloaded = userRepository.findByUsername("grace").orElseThrow();

        assertThat(reloaded.getProperties())
            .containsEntry("theme", "dark")
            .containsEntry("locale", "es-ES");
    }
}
