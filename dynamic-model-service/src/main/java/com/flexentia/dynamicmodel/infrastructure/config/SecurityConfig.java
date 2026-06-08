package com.flexentia.dynamicmodel.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Seguridad del Dynamic Model Service.
 *
 * - Stateless (sin sesiones).
 * - Todos los endpoints requieren JWT válido, excepto actuator básico.
 * - Endpoints de escritura (POST) requieren rol ADMIN.
 * - Rol extraído de la claim "roles" del JWT emitido por user-service.
 * - La clave pública RSA se configura en application.yml:
 *     spring.security.oauth2.resourceserver.jwt.public-key-location
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                // Swagger UI y especificación OpenAPI — acceso sin autenticación
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                // Escritura de entidades y registros: solo ADMIN
                .requestMatchers(HttpMethod.POST, "/api/v1/dynamic/entities/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/dynamic/records/**").hasRole("ADMIN")
                // Lectura: cualquier usuario autenticado
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
            .build();
    }

    /**
     * Extrae roles desde la claim "roles" del JWT y los convierte a GrantedAuthorities
     * con prefijo "ROLE_" (convención Spring Security para hasRole()).
     *
     * Ejemplo de JWT: {"roles": ["ADMIN", "USER"]}
     * → GrantedAuthorities: [ROLE_ADMIN, ROLE_USER]
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter grantedConverter = new JwtGrantedAuthoritiesConverter();
        grantedConverter.setAuthoritiesClaimName("roles");
        grantedConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(grantedConverter);
        return converter;
    }
}
