package com.flexentia.gateway.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Bean de decodificación JWT para el gateway.
 *
 * Carga la clave pública RSA en formato SubjectPublicKeyInfo (PEM "BEGIN PUBLIC KEY")
 * y construye un {@link NimbusReactiveJwtDecoder} que {@link com.flexentia.gateway.filter.JwtAuthFilter}
 * usa para verificar cada token entrante.
 *
 * El orden de resolución de la clave es:
 *   1. {@code app.jwt.public-key}  — string PEM inyectado via variable de entorno.
 *   2. {@code app.jwt.public-key-path} — recurso de classpath o filesystem.
 */
@Configuration
@RequiredArgsConstructor
public class JwtDecoderConfig {

    private final JwtProperties jwtProperties;

    @Bean
    public ReactiveJwtDecoder reactiveJwtDecoder() throws Exception {
        RSAPublicKey publicKey = loadPublicKey();
        return NimbusReactiveJwtDecoder.withPublicKey(publicKey).build();
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private RSAPublicKey loadPublicKey() throws Exception {
        String pem = jwtProperties.publicKey();
        if (pem == null || pem.isBlank()) {
            pem = readResource(jwtProperties.publicKeyPath());
        }
        // Eliminar cabecera/pie PEM y espacios en blanco
        String stripped = pem
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .replaceAll("\\s+", "");

        byte[] decoded = Base64.getDecoder().decode(stripped);
        X509EncodedKeySpec spec = new X509EncodedKeySpec(decoded);
        return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(spec);
    }

    private String readResource(String location) throws Exception {
        Resource resource = new DefaultResourceLoader().getResource(location);
        return resource.getContentAsString(StandardCharsets.UTF_8);
    }
}
