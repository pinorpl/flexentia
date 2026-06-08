package com.flexentia.user.application;

import com.flexentia.user.application.dto.AuthResponse;
import com.flexentia.user.application.dto.LoginRequest;
import com.flexentia.user.application.dto.RegisterRequest;
import com.flexentia.user.domain.exception.InvalidCredentialsException;
import com.flexentia.user.domain.exception.UserAlreadyExistsException;
import com.flexentia.user.domain.model.Email;
import com.flexentia.user.domain.model.Password;
import com.flexentia.user.domain.model.User;
import com.flexentia.user.domain.repository.UserRepository;
import com.flexentia.user.infrastructure.config.JwtProperties;
import com.flexentia.user.infrastructure.security.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;

/**
 * Servicio de aplicación: orquesta los casos de uso de autenticación.
 *
 * Responsabilidades:
 * - Validar reglas de dominio (via value objects).
 * - Coordinar repositorio, hash de contraseñas y generación de JWT.
 * - NO contiene lógica de negocio directa (esa vive en el dominio).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final JwtProperties jwtProperties;

    /**
     * Registra un nuevo usuario y devuelve un JWT.
     *
     * @throws UserAlreadyExistsException si username o email ya están en uso.
     * @throws IllegalArgumentException   si email o password no cumplen formato.
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        // 1. Validar con value objects (reglas de dominio)
        var email    = new Email(request.email());
        var password = new Password(request.password());

        // 2. Garantizar unicidad
        if (userRepository.existsByUsername(request.username())) {
            throw new UserAlreadyExistsException("Username already taken: " + request.username());
        }
        if (userRepository.existsByEmail(email.value())) {
            throw new UserAlreadyExistsException("Email already registered");
        }

        // 3. Construir entidad: BCrypt hashea la contraseña (factor de costo 10 por defecto)
        User user = User.builder()
            .username(request.username())
            .email(email.value())
            .passwordHash(passwordEncoder.encode(password.rawValue()))
            .properties(new HashMap<>())  // extensible para dynamic-model-service
            .build();

        user = userRepository.save(user);
        log.info("User registered successfully: {}", user.getUsername());

        return buildResponse(user);
    }

    /**
     * Autentica un usuario por username y contraseña.
     *
     * @throws InvalidCredentialsException con mensaje genérico (previene enumeración).
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        // Buscar sin distinguir si no existe o contraseña incorrecta (misma excepción)
        User user = userRepository.findByUsername(request.username())
            .orElseThrow(InvalidCredentialsException::new);

        // BCrypt.matches() es tiempo-constante: previene timing attacks
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            log.warn("Failed login attempt for username: {}", request.username());
            throw new InvalidCredentialsException();
        }

        log.info("User logged in: {}", user.getUsername());
        return buildResponse(user);
    }

    private AuthResponse buildResponse(User user) {
        String token = jwtTokenProvider.generateToken(user);
        return new AuthResponse(token, "Bearer", jwtProperties.expirationSeconds(), user.getUsername());
    }
}
