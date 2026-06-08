package com.flexentia.user.application.dto;

/**
 * DTO de respuesta tras registro o login exitoso.
 *
 * @param token      JWT firmado con RS256.
 * @param tokenType  Siempre "Bearer".
 * @param expiresIn  Segundos hasta expiración del token.
 * @param username   Identificador del usuario autenticado.
 */
public record AuthResponse(
    String token,
    String tokenType,
    long expiresIn,
    String username
) {}
