package com.vandank.wallet.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under {@code app.jwt.*}, bound from application.yml / environment variables.
 *
 * @param secret HMAC-SHA256 signing key; at least 32 bytes (256 bits), never committed for real envs
 * @param ttl    how long an access token is valid
 * @param issuer value of the "iss" claim; tokens from any other issuer are rejected
 */
@ConfigurationProperties("app.jwt")
public record JwtProperties(String secret, Duration ttl, String issuer) {

    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes for HS256");
        }
        if (ttl == null) {
            ttl = Duration.ofHours(1);
        }
        if (issuer == null || issuer.isBlank()) {
            issuer = "wallet-service";
        }
    }
}
