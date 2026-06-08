-- ─────────────────────────────────────────────────────────────────────────────
-- V1: Schema y tablas del Dynamic Model Service
-- El schema 'dynamic_model' aísla este bounded context en la BD compartida.
-- ─────────────────────────────────────────────────────────────────────────────

CREATE SCHEMA IF NOT EXISTS dynamic_model;

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- Definiciones de entidades dinámicas (p.ej. "sucursal", "producto")
CREATE TABLE dynamic_model.entity_definition
(
    id         UUID         NOT NULL DEFAULT gen_random_uuid(),
    name       VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_entity_definition PRIMARY KEY (id),
    CONSTRAINT uq_entity_name UNIQUE (name)
);

-- Atributos de cada entidad (p.ej. "direccion STRING required")
CREATE TABLE dynamic_model.attribute_definition
(
    id             UUID        NOT NULL DEFAULT gen_random_uuid(),
    entity_id      UUID        NOT NULL,
    attribute_name VARCHAR(100) NOT NULL,
    data_type      VARCHAR(20)  NOT NULL,    -- STRING | NUMBER | DATE | BOOLEAN
    required       BOOLEAN      NOT NULL DEFAULT false,

    CONSTRAINT pk_attribute_definition   PRIMARY KEY (id),
    CONSTRAINT fk_attribute_entity       FOREIGN KEY (entity_id)
        REFERENCES dynamic_model.entity_definition (id) ON DELETE CASCADE,
    CONSTRAINT uq_entity_attribute       UNIQUE (entity_id, attribute_name)
);

-- Registros dinámicos: instancias reales de cada tipo de entidad
CREATE TABLE dynamic_model.dynamic_record
(
    id             UUID        NOT NULL DEFAULT gen_random_uuid(),
    entity_id      UUID        NOT NULL,
    core_record_id UUID,                     -- vínculo opcional con otro microservicio
    properties     JSONB       NOT NULL DEFAULT '{}',
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_dynamic_record   PRIMARY KEY (id),
    CONSTRAINT fk_record_entity    FOREIGN KEY (entity_id)
        REFERENCES dynamic_model.entity_definition (id) ON DELETE CASCADE
);

CREATE INDEX idx_dynamic_record_entity_id  ON dynamic_model.dynamic_record (entity_id);
CREATE INDEX idx_dynamic_record_created_at ON dynamic_model.dynamic_record (created_at DESC);
CREATE INDEX idx_dynamic_record_core_id    ON dynamic_model.dynamic_record (core_record_id)
    WHERE core_record_id IS NOT NULL;
