package com.flexentia.user.domain.exception;

/**
 * Lanzada cuando las credenciales no son válidas.
 * El mensaje es deliberadamente genérico para prevenir enumeración de usuarios.
 */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid username or password");
    }
}
