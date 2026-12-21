package com.SamarthToge.PayCore.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Resolves the authenticated user's UUID from the active SecurityContext.
 */
@Component
public class CurrentUserProvider {

    public UUID getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authentication is required");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof AuthenticatedUser authenticatedUser) {
            return authenticatedUser.userId();
        }
        if (principal instanceof UUID uuid) {
            return uuid;
        }
        if (principal instanceof UserDetails userDetails) {
            return parseUuid(userDetails.getUsername());
        }
        if (principal instanceof String text) {
            return parseUuid(text);
        }
        throw new AccessDeniedException("Unsupported authentication principal");
    }

    private UUID parseUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw new AccessDeniedException("Authenticated principal is not a valid user UUID");
        }
    }
}
