package com.ielts.platform.business.admin.account.dto;

/**
 * Contract {@code AdminAccountItem}: one STUDENT or ADMIN account. {@code lastActiveAt} is always
 * null in this batch (refresh tokens are deliberately not queried for it).
 */
public record AdminAccountItemDto(
        String userId,
        String email,
        String displayName,
        String role,
        String status,
        boolean mustChangePassword,
        int failedLoginCount,
        String lockedUntil,
        String createdAt,
        String lastActiveAt
) {
}
