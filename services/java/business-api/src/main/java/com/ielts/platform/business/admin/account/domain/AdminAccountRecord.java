package com.ielts.platform.business.admin.account.domain;

import com.ielts.platform.business.identity.security.UserRole;

import java.time.Instant;
import java.util.UUID;

/**
 * Row view of one manageable account (users joined with user_profiles). Never exposed directly
 * over HTTP; the service maps it to contract DTOs so password hashes cannot leak. Only accounts
 * whose role is STUDENT or ADMIN are ever materialized from the mapper.
 */
public record AdminAccountRecord(
        UUID userId,
        String email,
        String displayName,
        UserRole role,
        String status,
        boolean mustChangePassword,
        int failedLoginCount,
        Instant lockedUntil,
        Instant createdAt
) {
}
