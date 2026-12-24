package com.ielts.platform.business.identity.security;

/**
 * Maps {@link UserRole} to Spring Security granted authorities.
 *
 * <p>Spring Security's {@code hasRole("X")} / {@code hasAnyRole("X", ...)} checks for the authority
 * {@code ROLE_X}. Keeping the prefix here guarantees the prefix and role names never drift apart.
 */
public final class RoleAuthority {

    public static final String PREFIX = "ROLE_";

    public static String of(UserRole role) {
        if (role == null) {
            throw new IllegalArgumentException("role must not be null");
        }
        return PREFIX + role.name();
    }

    private RoleAuthority() {
    }
}
