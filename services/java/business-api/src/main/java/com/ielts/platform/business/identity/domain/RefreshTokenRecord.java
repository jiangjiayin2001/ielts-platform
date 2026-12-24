package com.ielts.platform.business.identity.domain;

import java.time.Instant;
import java.util.UUID;

/** Row of {@code refresh_tokens}; tokenHash is the only token representation stored. */
public record RefreshTokenRecord(
        UUID id,
        UUID userId,
        String tokenHash,
        UUID familyId,
        Instant expiresAt,
        Instant revokedAt,
        UUID replacedBy,
        Instant createdAt
) {
    public boolean isActive(Instant now) {
        return revokedAt == null && expiresAt.isAfter(now);
    }
}
