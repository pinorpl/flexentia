package com.flexentia.dynamicmodel.infrastructure.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * Metadatos OpenAPI 3.0 para el Dynamic Model Service.
 *
 * Todos los endpoints de este servicio requieren JWT (bearerAuth).
 * Los controladores lo declaran con @SecurityRequirement(name = "bearerAuth").
 */
@Configuration
@OpenAPIDefinition(
    info = @Info(
        title       = "Dynamic Model Service API",
        version     = "1.0",
        description = "Gestión de entidades de contenido dinámico y sus registros. " +
                      "Escritura (POST) requiere rol ADMIN; lectura (GET) requiere usuario autenticado."
    )
)
@SecurityScheme(
    name         = "bearerAuth",
    type         = SecuritySchemeType.HTTP,
    scheme       = "bearer",
    bearerFormat = "JWT",
    description  = "JWT obtenido desde el User Service (POST /api/v1/auth/login)"
)
public class OpenApiConfig {}
