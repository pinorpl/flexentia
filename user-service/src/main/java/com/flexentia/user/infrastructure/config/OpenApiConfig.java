package com.flexentia.user.infrastructure.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * Metadatos OpenAPI 3.0 para el User Service.
 *
 * El esquema de seguridad "bearerAuth" habilita el botón "Authorize" en Swagger UI.
 * Los endpoints que requieren JWT deben anotarse con @SecurityRequirement(name = "bearerAuth").
 * Los endpoints públicos (register, login) no llevan dicha anotación.
 */
@Configuration
@OpenAPIDefinition(
    info = @Info(
        title       = "User Service API",
        version     = "1.0",
        description = "Autenticación, registro y gestión de usuarios."
    )
)
@SecurityScheme(
    name         = "bearerAuth",
    type         = SecuritySchemeType.HTTP,
    scheme       = "bearer",
    bearerFormat = "JWT",
    description  = "JWT emitido por POST /api/v1/auth/login o /api/v1/auth/register"
)
public class OpenApiConfig {}
