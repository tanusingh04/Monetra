package com.payflow.api.security;

import com.payflow.core.domain.user.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenProviderTest {

    private static final String VALID_BASE64_SECRET =
            Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef0123456789abcdef".getBytes());

    @Test
    @DisplayName("Rejects null or blank JWT secret at startup")
    void rejectsNullOrBlankSecret() {
        assertThatThrownBy(() -> new JwtTokenProvider(null, 900_000))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be configured");
        assertThatThrownBy(() -> new JwtTokenProvider("   ", 900_000))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be configured");
    }

    @Test
    @DisplayName("Rejects JWT secrets shorter than 32 bytes")
    void rejectsShortSecret() {
        String shortRaw = "too-short-secret";
        assertThatThrownBy(() -> new JwtTokenProvider(shortRaw, 900_000))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");

        String shortBase64 = Base64.getEncoder().encodeToString("short-16-bytes!!".getBytes());
        assertThatThrownBy(() -> new JwtTokenProvider(shortBase64, 900_000))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    @DisplayName("Generates and validates JWT token with valid >=32-byte secret")
    void generatesAndValidatesToken() {
        JwtTokenProvider provider = new JwtTokenProvider(VALID_BASE64_SECRET, 900_000);
        UUID userId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(
                userId, "alice", "alice@test.com", "hashed",
                List.of(new SimpleGrantedAuthority(UserRole.ROLE_USER.name()))
        );
        var auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

        String token = provider.generateToken(auth);
        assertThat(provider.validateToken(token)).isTrue();
        assertThat(provider.getUserIdFromToken(token)).isEqualTo(userId);
    }
}
