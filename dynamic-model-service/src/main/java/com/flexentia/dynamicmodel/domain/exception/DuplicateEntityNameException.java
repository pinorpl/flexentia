package com.flexentia.dynamicmodel.domain.exception;

public class DuplicateEntityNameException extends RuntimeException {

    public DuplicateEntityNameException(String name) {
        super("Entity definition already exists with name: '" + name + "'");
    }
}
