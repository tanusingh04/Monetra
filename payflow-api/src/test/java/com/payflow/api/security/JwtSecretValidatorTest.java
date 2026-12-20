package com.payflow.api.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtSecretValidatorTest {

    @Test
    @DisplayName("Fails when secret is missing or blank")
    void failsWhenMissingOrBlank() {
        MockEnvironment env = new MockEnvironment();
        assertThatThrownBy(() -> new JwtSecretValidator(null, env).validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_JWT_SECRET");
        assertThatThrownBy(() -> new JwtSecretValidator("   ", env).validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_JWT_SECRET");
    }

    @Test
    @DisplayName("Fails when secret is shorter than 32 bytes")
    void failsWhenTooShort() {
        MockEnvironment env = new MockEnvironment();
        assertThatThrownBy(() -> new JwtSecretValidator("short-secret-value", env).validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    @DisplayName("Fails when secret contains weak placeholder outside test profile")
    void failsOnWeakPlaceholderOutsideTestProfile() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        assertThatThrownBy(() -> new JwtSecretValidator("change-me-0123456789abcdef0123456789abcdef", prodEnv).validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("weak/placeholder");

        assertThatThrownBy(() -> new JwtSecretValidator("test-only-secret-not-for-production-0123456789abcdef", prodEnv).validate())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("weak/placeholder");
    }

    @Test
    @DisplayName("Allows documented fake test secret under test profile")
    void allowsFakeSecretInTestProfile() {
        MockEnvironment testEnv = new MockEnvironment();
        testEnv.setActiveProfiles("test");
        assertThatCode(() -> new JwtSecretValidator("test-only-secret-not-for-production-0123456789abcdef", testEnv).validate())
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Accepts strong random secret in prod profile")
    void acceptsStrongSecret() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        String strongHex = "9f3c7e1a5b8d2f4e6a0c9b1d3f5e7a9c2b4d6f8e0a1c3e5b7d9f1a3c5e7b9d0f";
        assertThatCode(() -> new JwtSecretValidator(strongHex, prodEnv).validate())
                .doesNotThrowAnyException();
    }
}
