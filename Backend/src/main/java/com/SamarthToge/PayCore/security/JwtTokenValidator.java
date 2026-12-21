package com.SamarthToge.PayCore.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Verifies HMAC-signed access JWTs issued by the PayCore Auth Server.
 * Fails closed when {@code security.jwt.secret} is not configured.
 */
@Component
public class JwtTokenValidator {

    private final SecretKey signingKey;
    private final String expectedIssuer;

    public JwtTokenValidator(
            @Value("${security.jwt.secret:}") String secret,
            @Value("${security.jwt.issuer:api.paycore.local}") String expectedIssuer
    ) {
        if (secret != null && !secret.isBlank() && secret.getBytes(StandardCharsets.UTF_8).length >= 32) {
            this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        } else {
            this.signingKey = null;
        }
        this.expectedIssuer = expectedIssuer;
    }

    public boolean isConfigured() {
        return signingKey != null;
    }

    public Optional<AuthenticatedUser> validateAccessToken(String token) {
        if (signingKey == null || token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(expectedIssuer)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            if (!"access".equals(claims.get("type", String.class))) {
                return Optional.empty();
            }

            UUID userId = UUID.fromString(claims.getSubject());
            String email = claims.get("email", String.class);
            List<String> roles = extractRoles(claims.get("roles"));
            return Optional.of(new AuthenticatedUser(userId, email, roles));
        } catch (JwtException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private List<String> extractRoles(Object rawRoles) {
        if (rawRoles instanceof Collection<?> collection) {
            return collection.stream().map(Object::toString).toList();
        }
        return List.of();
    }
}
