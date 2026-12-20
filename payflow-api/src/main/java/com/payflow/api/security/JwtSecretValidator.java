package com.payflow.api.security;

import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Fails application startup immediately if app.jwt.secret (APP_JWT_SECRET) is missing,
 * too short (< 32 bytes), or matches a known weak/placeholder value outside the test profile.
 */
@Component
public class JwtSecretValidator {

    public static final int MIN_SECRET_BYTES = 32;

    private static final List<String> WEAK_MARKERS = List.of(
            "change-me",
            "change_me",
            "changeme",
            "replace_me",
            "replace-me",
            "replace-with",
            "your-secret",
            "example-secret",
            "test-only-secret"
    );

    private final String secret;
    private final Environment environment;

    public JwtSecretValidator(
            @Value("${app.jwt.secret:}") String secret,
            Environment environment) {
        this.secret = secret;
        this.environment = environment;
    }

    @PostConstruct
    public void validate() {
        boolean isTestProfile = environment.acceptsProfiles(Profiles.of("test"));
        validateSecret(secret, isTestProfile);
    }

    public static byte[] decodeAndValidate(String secret, boolean isTestProfile) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "APP_JWT_SECRET (app.jwt.secret) must be configured and non-blank. " +
                    "Generate one with: openssl rand -hex 32");
        }

        if (!isTestProfile) {
            String normalized = secret.trim().toLowerCase(Locale.ROOT);
            for (String marker : WEAK_MARKERS) {
                if (normalized.contains(marker)) {
                    throw new IllegalStateException(
                            "APP_JWT_SECRET (app.jwt.secret) contains weak/placeholder value '" + marker +
                            "'. Provide a cryptographically random secret generated with: openssl rand -hex 32");
                }
            }
        }

        byte[] keyBytes = decodeSecretBytes(secret);
        if (keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "APP_JWT_SECRET (app.jwt.secret) must be at least " + MIN_SECRET_BYTES +
                    " bytes after decoding (got " + keyBytes.length + " bytes). " +
                    "Generate one with: openssl rand -hex 32");
        }
        return keyBytes;
    }

    public static void validateSecret(String secret, boolean isTestProfile) {
        decodeAndValidate(secret, isTestProfile);
    }

    public static byte[] decodeSecretBytes(String secret) {
        try {
            return Decoders.BASE64.decode(secret);
        } catch (DecodingException | IllegalArgumentException e) {
            return secret.getBytes(StandardCharsets.UTF_8);
        }
    }
}
