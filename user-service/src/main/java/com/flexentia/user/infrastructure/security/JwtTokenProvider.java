package com.flexentia.user.infrastructure.security;

import com.flexentia.user.domain.model.User;
import com.flexentia.user.infrastructure.config.JwtProperties;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ResourceLoader;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPrivateKey;
import java.time.Instant;
import java.util.Date;

/**
 * Genera tokens JWT firmados con RS256.
 *
 * Carga de clave privada (orden de prioridad):
 *   1. {@code app.jwt.private-key}      — PEM completo inyectado como variable de entorno.
 *   2. {@code app.jwt.private-key-path} — ruta classpath: o file: al PEM.
 *
 * Un único constructor público garantiza que Spring lo detecta sin ambigüedad,
 * independientemente de la versión de Spring Framework.
 *
 * Nimbus JOSE+JWT viene transitivo desde spring-security-oauth2-jose.
 */
@Component
@Slf4j
public class JwtTokenProvider {

    private final RSAPrivateKey privateKey;
    private final JwtProperties jwtProperties;

    public JwtTokenProvider(JwtProperties jwtProperties, ResourceLoader resourceLoader)
            throws IOException {
        this.jwtProperties = jwtProperties;
        this.privateKey    = loadPrivateKey(jwtProperties, resourceLoader);
        log.info("JWT TokenProvider initialized — issuer: {}, expiration: {}min",
            jwtProperties.issuer(), jwtProperties.expirationMinutes());
    }

    // ── API pública ───────────────────────────────────────────────────────────

    /**
     * Genera un JWT firmado con RS256.
     * Claims: sub (UUID del usuario), username, email, roles, iss, iat, exp.
     *
     * El claim "roles" es una lista de strings (ej. ["USER", "ADMIN"]) que
     * dynamic-model-service consume via JwtGrantedAuthoritiesConverter para
     * autorizar endpoints protegidos con hasRole("ADMIN").
     */
    public String generateToken(User user) {
        try {
            var signer = new RSASSASigner(privateKey);

            Instant now = Instant.now();
            var claims = new JWTClaimsSet.Builder()
                .subject(user.getId().toString())
                .issuer(jwtProperties.issuer())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(jwtProperties.expirationSeconds())))
                .claim("username", user.getUsername())
                .claim("email",    user.getEmail())
                .claim("roles",    user.getRoles())
                .build();

            var jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .type(JOSEObjectType.JWT)
                    .build(),
                claims
            );
            jwt.sign(signer);

            return jwt.serialize();

        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to sign JWT", e);
        }
    }

    // ── carga de clave ────────────────────────────────────────────────────────

    private static RSAPrivateKey loadPrivateKey(JwtProperties props, ResourceLoader loader)
            throws IOException {

        final InputStream is;

        if (!props.privateKey().isBlank()) {
            log.debug("Loading JWT private key from property app.jwt.private-key");
            is = new ByteArrayInputStream(
                props.privateKey().getBytes(StandardCharsets.UTF_8));

        } else if (!props.privateKeyPath().isBlank()) {
            log.debug("Loading JWT private key from path: {}", props.privateKeyPath());
            is = loader.getResource(props.privateKeyPath()).getInputStream();

        } else {
            throw new IllegalStateException(
                "JWT private key not configured. " +
                "Set JWT_PRIVATE_KEY (PEM string) or JWT_PRIVATE_KEY_PATH (file path).");
        }

        // RsaKeyConverters.pkcs8() parsea PEM PKCS8 (-----BEGIN PRIVATE KEY-----).
        return RsaKeyConverters.pkcs8().convert(is);
    }
}
