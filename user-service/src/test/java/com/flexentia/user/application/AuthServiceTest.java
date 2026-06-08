package com.flexentia.user.application;

import com.flexentia.user.application.dto.AuthResponse;
import com.flexentia.user.application.dto.LoginRequest;
import com.flexentia.user.application.dto.RegisterRequest;
import com.flexentia.user.domain.exception.InvalidCredentialsException;
import com.flexentia.user.domain.exception.UserAlreadyExistsException;
import com.flexentia.user.domain.model.User;
import com.flexentia.user.domain.repository.UserRepository;
import com.flexentia.user.infrastructure.config.JwtProperties;
import com.flexentia.user.infrastructure.security.JwtTokenProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.HashMap;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Tests unitarios del AuthService con Mockito strict (modo por defecto).
 *
 * Regla: cada test declara SOLO los stubs que realmente invoca su ruta de ejecución.
 * Razón: MockitoExtension activa STRICT_STUBS, que falla en UnnecessaryStubbingException
 * si un stub se declara pero nunca se invoca — señal de test mal diseñado o lógica cambiada.
 *
 * No se usa @BeforeEach para stubs globales porque no todos los tests llegan
 * a buildResponse() (los que lanzan excepción abortan antes) y jwtProperties.issuer()
 * nunca se invoca desde AuthService (solo desde JwtTokenProvider, que está mockeado).
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AuthService")
class AuthServiceTest {

    @Mock private UserRepository   userRepository;
    @Mock private PasswordEncoder  passwordEncoder;
    @Mock private JwtTokenProvider jwtTokenProvider;
    @Mock private JwtProperties    jwtProperties;

    @InjectMocks
    private AuthService authService;

    // ── Helpers ──────────────────────────────────────────────────────────────

    private static User buildSavedUser(String username, String email) {
        return User.builder()
            .username(username)
            .email(email)
            .passwordHash("$2a$12$hashedpassword")
            .properties(new HashMap<>())
            .build();
    }

    // ── register() ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("register()")
    class RegisterTests {

        @Test
        @DisplayName("registra usuario y devuelve JWT cuando los datos son válidos")
        void register_success() {
            var request = new RegisterRequest("john_doe", "john@example.com", "password1");

            when(userRepository.existsByUsername("john_doe")).thenReturn(false);
            when(userRepository.existsByEmail("john@example.com")).thenReturn(false);
            when(passwordEncoder.encode("password1")).thenReturn("$2a$12$hashed");
            when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
            when(jwtTokenProvider.generateToken(any(User.class))).thenReturn("jwt-token-abc");
            // expirationSeconds() se invoca en buildResponse() → solo necesario en el camino feliz
            when(jwtProperties.expirationSeconds()).thenReturn(3600L);

            AuthResponse response = authService.register(request);

            assertThat(response.token()).isEqualTo("jwt-token-abc");
            assertThat(response.tokenType()).isEqualTo("Bearer");
            assertThat(response.expiresIn()).isEqualTo(3600L);
            assertThat(response.username()).isEqualTo("john_doe");

            // Verifica que BCrypt recibió la contraseña en texto plano
            verify(passwordEncoder).encode("password1");
            // Verifica que el User persistido tiene el hash, nunca el texto plano
            verify(userRepository).save(argThat(u ->
                u.getPasswordHash().equals("$2a$12$hashed") &&
                u.getEmail().equals("john@example.com")
            ));
        }

        @Test
        @DisplayName("lanza UserAlreadyExistsException si el username ya existe")
        void register_throwsException_whenUsernameAlreadyExists() {
            // Flujo: Email OK → Password OK → existsByUsername=true → lanza antes de save/JWT
            var request = new RegisterRequest("existing_user", "new@example.com", "password1");
            when(userRepository.existsByUsername("existing_user")).thenReturn(true);

            assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(UserAlreadyExistsException.class)
                .hasMessageContaining("existing_user");

            verify(userRepository, never()).save(any());
            verify(jwtTokenProvider, never()).generateToken(any());
        }

        @Test
        @DisplayName("lanza UserAlreadyExistsException si el email ya está registrado")
        void register_throwsException_whenEmailAlreadyExists() {
            // Flujo: Email OK → Password OK → existsByUsername=false → existsByEmail=true → lanza
            var request = new RegisterRequest("new_user", "taken@example.com", "password1");
            when(userRepository.existsByUsername("new_user")).thenReturn(false);
            when(userRepository.existsByEmail("taken@example.com")).thenReturn(true);

            assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(UserAlreadyExistsException.class);

            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("lanza IllegalArgumentException si el email tiene formato inválido")
        void register_throwsException_whenEmailFormatInvalid() {
            // Flujo: new Email("not-an-email") lanza ANTES de cualquier llamada al repositorio
            // → no se configura ningún stub de userRepository (cualquiera sería UnnecessaryStubbing)
            var request = new RegisterRequest("user1", "not-an-email", "password1");

            assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid email");
        }

        @Test
        @DisplayName("lanza IllegalArgumentException si la contraseña no tiene dígitos")
        void register_throwsException_whenPasswordHasNoDigits() {
            // Flujo: Email OK → new Password("onlyletters") lanza ANTES de existsByUsername
            // → ningún stub de repositorio es necesario ni legal aquí
            var request = new RegisterRequest("user1", "user@example.com", "onlyletters");

            assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("digit");
        }
    }

    // ── login() ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("login()")
    class LoginTests {

        @Test
        @DisplayName("devuelve JWT cuando las credenciales son correctas")
        void login_success() {
            var request = new LoginRequest("john_doe", "password1");
            User user   = buildSavedUser("john_doe", "john@example.com");

            when(userRepository.findByUsername("john_doe")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("password1", user.getPasswordHash())).thenReturn(true);
            when(jwtTokenProvider.generateToken(user)).thenReturn("jwt-login-token");
            // expirationSeconds() se invoca en buildResponse() → solo en el camino feliz
            when(jwtProperties.expirationSeconds()).thenReturn(3600L);

            AuthResponse response = authService.login(request);

            assertThat(response.token()).isEqualTo("jwt-login-token");
            assertThat(response.username()).isEqualTo("john_doe");
        }

        @Test
        @DisplayName("lanza InvalidCredentialsException si el usuario no existe")
        void login_throwsException_whenUserNotFound() {
            // Flujo: findByUsername vacío → lanza; nunca llega a passwordEncoder ni JWT
            var request = new LoginRequest("ghost_user", "password1");
            when(userRepository.findByUsername("ghost_user")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class)
                // Mensaje genérico: no revela si el usuario existe o no (previene enumeración)
                .hasMessageContaining("Invalid username or password");
        }

        @Test
        @DisplayName("lanza InvalidCredentialsException si la contraseña es incorrecta")
        void login_throwsException_whenPasswordDoesNotMatch() {
            // Flujo: usuario encontrado → matches=false → lanza antes de generateToken
            var request = new LoginRequest("john_doe", "wrong_pass1");
            User user   = buildSavedUser("john_doe", "john@example.com");

            when(userRepository.findByUsername("john_doe")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("wrong_pass1", user.getPasswordHash())).thenReturn(false);

            assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class);

            // El JWT nunca debe generarse si las credenciales fallan
            verify(jwtTokenProvider, never()).generateToken(any());
        }
    }
}
