package com.flexentia.user.application.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * DTO de entrada para autenticación.
 * El login se realiza por username para simplicidad; puede extenderse a email.
 */
public record LoginRequest(

    @NotBlank(message = "Username is required")
    String username,

    @NotBlank(message = "Password is required")
    String password
) {}
