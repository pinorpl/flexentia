package com.flexentia.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.header.ContentSecurityPolicyServerHttpHeadersWriter;
import org.springframework.security.web.server.header.ReferrerPolicyServerHttpHeadersWriter;

/**
 * Configuración de Spring Security para el gateway (WebFlux / reactive).
 *
 * Toda la lógica de autorización se delega al {@link com.flexentia.gateway.filter.JwtAuthFilter}
 * (GlobalFilter de orden -1) para tener un punto único de validación JWT.
 * Spring Security queda configurado únicamente como:
 *   - CSRF desactivado (API stateless).
 *   - Todas las rutas permitidas ({@code permitAll}): el filtro de gateway es quien rechaza.
 *   - Cabeceras de seguridad: CSP, Referrer-Policy (X-Content-Type-Options y X-Frame-Options
 *     los añade Spring Security WebFlux por defecto).
 *
 * De este modo evitamos duplicar la validación de tokens y mantenemos el control
 * de cabeceras de error en un solo lugar.
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        return http
            .csrf(ServerHttpSecurity.CsrfSpec::disable)
            .authorizeExchange(ex -> ex.anyExchange().permitAll())
            .headers(headers -> headers
                .contentSecurityPolicy(csp -> csp
                    .policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                .referrerPolicy(referrer -> referrer
                    .policy(ReferrerPolicyServerHttpHeadersWriter.ReferrerPolicy.NO_REFERRER))
            )
            .build();
    }
}
