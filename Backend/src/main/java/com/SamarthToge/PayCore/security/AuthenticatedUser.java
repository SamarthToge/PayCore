package com.SamarthToge.PayCore.security;

import java.util.List;
import java.util.UUID;

/**
 * Immutable authenticated user principal extracted from a verified Bearer JWT.
 */
public record AuthenticatedUser(
        UUID userId,
        String email,
        List<String> roles
) {
}
