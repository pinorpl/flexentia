package com.flexentia.user.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Propiedades de configuración JWT (tipadas, validadas por Spring Boot).
 * Registrada en UserServiceApplication con @EnableConfigurationProperties.
 *
 * Binding desde app.jwt.* en application.yml.
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
    @DefaultValue("") String privateKey,
    @DefaultValue("") String privateKeyPath,
    @DefaultValue("60") long expirationMinutes,
    @DefaultValue("flexentia") String issuer
) {
    /** Convierte minutos a segundos para el campo expiresIn del response. */
    public long expirationSeconds() {
        return expirationMinutes * 60;
    }
}
