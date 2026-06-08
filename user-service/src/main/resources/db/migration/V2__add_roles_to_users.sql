-- ─────────────────────────────────────────────────────────────────────────────
-- V2: Columna roles en la tabla de usuarios
--
-- Se almacena como JSONB array de strings (ej. ["USER", "ADMIN"]) para mantener
-- consistencia con el campo properties y facilitar la consulta con operadores
-- JSONB de PostgreSQL.
--
-- El default '["USER", "ADMIN"]' otorga acceso completo a todos los usuarios
-- registrados. En un entorno multi-tenant con roles diferenciados se cambiaría
-- a '["USER"]' y se añadiría un endpoint de administración para promover usuarios.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE user_service.users
    ADD COLUMN roles JSONB NOT NULL DEFAULT '["USER", "ADMIN"]';

-- Actualizar usuarios existentes que puedan haber quedado sin roles
UPDATE user_service.users SET roles = '["USER", "ADMIN"]' WHERE roles IS NULL OR roles = '[]';
