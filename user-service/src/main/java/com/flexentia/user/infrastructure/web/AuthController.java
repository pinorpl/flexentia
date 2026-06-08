package com.flexentia.user.infrastructure.web;

import com.flexentia.user.application.AuthService;
import com.flexentia.user.application.dto.AuthResponse;
import com.flexentia.user.application.dto.LoginRequest;
import com.flexentia.user.application.dto.RegisterRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Controlador REST para autenticación.
 *
 * Endpoints:
 *   POST /api/v1/auth/register → 201 Created + JWT
 *   POST /api/v1/auth/login    → 200 OK + JWT
 *
 * El controlador solo delega al servicio de aplicación.
 * Manejo de errores centralizado en GlobalExceptionHandler.
 */
@Tag(name = "Auth", description = "Registro y autenticación de usuarios. Endpoints públicos — no requieren JWT.")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final AuthService authService;

    /**
     * Registra un nuevo usuario.
     *
     * @param request Datos de registro validados con Bean Validation.
     * @return 201 con JWT y datos básicos del usuario.
     */
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        log.debug("Register request for username: {}", request.username());
        AuthResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Autentica un usuario existente.
     *
     * @param request Credenciales validadas con Bean Validation.
     * @return 200 con JWT renovado.
     */
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        log.debug("Login request for username: {}", request.username());
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(response);
    }
}
