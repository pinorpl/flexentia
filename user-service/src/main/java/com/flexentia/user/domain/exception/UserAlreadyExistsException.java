package com.flexentia.user.domain.exception;

/** Lanzada cuando se intenta registrar un username o email ya existente. */
public class UserAlreadyExistsException extends RuntimeException {

    public UserAlreadyExistsException(String message) {
        super(message);
    }
}
