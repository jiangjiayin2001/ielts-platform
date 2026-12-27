package com.ielts.platform.business.identity.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/**
 * Accessor for the authenticated caller derived from the validated JWT.
 *
 * <p>{@code sub} carries the user identifier (UUID string). The {@code role} claim is translated
 * by the authentication converter into a Spring Security authority; role checks read that
 * authority, never client-supplied request data.
 */
public final class CurrentUser {

    public static final String USER_ID_CLAIM = "sub";

    private CurrentUser() {
    }

    /**
     * Returns the authenticated user id. Throws {@link IllegalStateException} when called outside
     * an authenticated request; the security filter chain rejects such requests before reaching
     * controllers, so this indicates a programming error.
     */
    public static UUID requireUserId() {
        JwtAuthenticationToken authentication = currentJwtAuthentication()
                .orElseThrow(() -> new IllegalStateException("Authenticated JWT principal is required"));
        return parseUuid(authentication.getToken().getClaimAsString(USER_ID_CLAIM), USER_ID_CLAIM);
    }

    /**
     * Returns the single role granted to the current caller. Intended for service-layer checks in
     * T07 (defense in depth alongside the HTTP security rules).
     *
     * @throws IllegalStateException if called without an authenticated JWT principal
     * @throws AccessDeniedException if no known role authority is granted (translated to 403
     *                               {@code FORBIDDEN} by the security filter chain)
     */
    public static UserRole requireRole() {
        JwtAuthenticationToken authentication = currentJwtAuthentication()
                .orElseThrow(() -> new IllegalStateException("Authenticated JWT principal is required"));
        Collection<GrantedAuthority> authorities = authentication.getAuthorities();
        for (UserRole role : UserRole.values()) {
            if (hasAuthority(authorities, RoleAuthority.of(role))) {
                return role;
            }
        }
        throw new AccessDeniedException("Access is denied.");
    }

    /**
     * Requires the {@link UserRole#ADMIN} role; throws {@link AccessDeniedException} (403) for any
     * other role or for a token without a recognized role.
     */
    public static UserRole requireAdmin() {
        UserRole role = requireRole();
        if (role != UserRole.ADMIN) {
            throw new AccessDeniedException("Access is denied.");
        }
        return role;
    }

    /**
     * Requires the {@link UserRole#OPS} role; throws {@link AccessDeniedException} (403) for any
     * other role or for a token without a recognized role. Symmetric to {@link #requireAdmin()}:
     * an ADMIN token is not granted operations access.
     */
    public static UserRole requireOps() {
        UserRole role = requireRole();
        if (role != UserRole.OPS) {
            throw new AccessDeniedException("Access is denied.");
        }
        return role;
    }

    private static boolean hasAuthority(Collection<GrantedAuthority> authorities, String authority) {
        if (authorities == null) {
            return false;
        }
        for (GrantedAuthority granted : authorities) {
            if (granted != null && authority.equals(granted.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    private static Optional<JwtAuthenticationToken> currentJwtAuthentication() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuthenticationToken) {
            return Optional.of(jwtAuthenticationToken);
        }
        return Optional.empty();
    }

    private static UUID parseUuid(String value, String claimName) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("JWT claim '" + claimName + "' is missing");
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("JWT claim '" + claimName + "' is not a valid UUID");
        }
    }
}
