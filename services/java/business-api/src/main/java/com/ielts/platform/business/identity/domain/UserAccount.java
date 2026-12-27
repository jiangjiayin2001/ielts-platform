package com.ielts.platform.business.identity.domain;

import com.ielts.platform.business.identity.security.UserRole;

import java.time.Instant;
import java.util.UUID;

/**
 * Joined view of {@code users} and {@code user_profiles}. Never exposed directly in HTTP responses;
 * controllers map to contract DTOs so password hashes cannot leak.
 */
public record UserAccount(
        UUID id,
        String email,
        String passwordHash,
        UserRole role,
        String status,
        String displayName,
        String timezone,
        String locale,
        Instant createdAt,
        boolean mustChangePassword,
        int failedLoginCount,
        Instant lockedUntil,
        Instant passwordChangedAt
) {
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_DISABLED = "DISABLED";
    public static final String STATUS_LOCKED = "LOCKED";
}
