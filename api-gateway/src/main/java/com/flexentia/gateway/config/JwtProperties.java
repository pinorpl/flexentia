package com.flexentia.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Propiedades de JWT para el gateway.
 *
 * La clave pública RSA se puede proporcionar de dos formas (en orden de prioridad):
 *   1. {@code app.jwt.public-key}  — string PEM completo (útil para Kubernetes Secrets / vars de entorno).
 *   2. {@code app.jwt.public-key-path} — ruta a un recurso (classpath o file-system).
 *
 * En desarrollo se usa el fichero {@code classpath:keys/public-dev.pem} por defecto.
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
    @DefaultValue("") String publicKey,
    @DefaultValue("classpath:keys/public-dev.pem") String publicKeyPath,
    @DefaultValue("flexentia") String issuer
) {}
