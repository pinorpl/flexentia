package com.flexentia.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/**
 * Propiedades operativas del gateway.
 *
 * {@code app.gateway.public-paths} define las rutas que NO requieren JWT.
 * Acepta patrones Ant: {@code /api/v1/auth/**}, {@code /actuator/health}, etc.
 */
@ConfigurationProperties(prefix = "app.gateway")
public record GatewayProperties(
    @DefaultValue({"/api/v1/auth/**", "/actuator/health", "/actuator/info", "/fallback/**"})
    List<String> publicPaths
) {}
