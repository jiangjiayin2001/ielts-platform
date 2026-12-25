package com.ielts.platform.business.admin.account.domain;

import com.ielts.platform.business.identity.security.UserRole;

import java.time.Instant;
import java.util.UUID;

/**
 * Input for creating one administrator-provisioned account. The password hash is already
 * encoded by the service (BCrypt cost 12) and the plaintext never enters this record.
 */
public record NewAccount(
        UUID userId,
        String email,
        String displayName,
        String passwordHash,
        UserRole role,
        String status,
        boolean mustChangePassword,
        Instant createdAt
) {
}
