package com.ielts.platform.business.admin.domain;

import com.ielts.platform.business.identity.security.UserRole;

import java.time.Instant;
import java.util.UUID;

/**
 * Persistence projection of one student account for admin endpoints.
 *
 * <p>Contains the raw {@code email} only inside the service/repository boundary so it can be
 * masked; it is never mapped directly into an HTTP response or an audit entry.
 */
public record AdminStudentRecord(
        UUID id,
        String email,
        String displayName,
        StudentStatus status,
        UserRole role,
        String timezone,
        String locale,
        Instant createdAt,
        Instant lastLoginAt,
        int activeSessionCount
) {
}
