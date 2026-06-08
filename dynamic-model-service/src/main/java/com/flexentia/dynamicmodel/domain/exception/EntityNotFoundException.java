package com.flexentia.dynamicmodel.domain.exception;

import java.util.UUID;

public class EntityNotFoundException extends RuntimeException {

    public EntityNotFoundException(UUID id) {
        super("Entity definition not found with id: " + id);
    }

    public EntityNotFoundException(String name) {
        super("Entity definition not found with name: '" + name + "'");
    }
}
