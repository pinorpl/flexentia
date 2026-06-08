-- ─────────────────────────────────────────────────────────────────────────────
-- V1: Schema y tabla de usuarios
-- El schema 'user_service' aísla este microservicio en la base de datos compartida.
-- ─────────────────────────────────────────────────────────────────────────────

-- Schema propio del microservicio (DDD: bounded context a nivel de schema)
CREATE SCHEMA IF NOT EXISTS user_service;

-- Extensión para generación de UUIDs en servidor (PostgreSQL 13+ incluye gen_random_uuid())
CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE user_service.users
(
    id            UUID         NOT NULL DEFAULT gen_random_uuid(),
    username      VARCHAR(50)  NOT NULL,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT NOW(),
    -- JSONB: campo extensible para metadatos dinámicos (conectará con dynamic-model-service)
    properties    JSONB        NOT NULL DEFAULT '{}',

    CONSTRAINT pk_users PRIMARY KEY (id)
);

-- Índices únicos (más eficientes que UNIQUE CONSTRAINT para búsquedas frecuentes)
CREATE UNIQUE INDEX uq_users_username ON user_service.users (username);
CREATE UNIQUE INDEX uq_users_email    ON user_service.users (email);

-- Índice operacional: listado de usuarios recientes, auditoría
CREATE INDEX idx_users_created_at ON user_service.users (created_at DESC);
