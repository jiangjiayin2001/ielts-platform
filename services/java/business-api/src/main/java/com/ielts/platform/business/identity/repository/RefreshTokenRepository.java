package com.ielts.platform.business.identity.repository;

import com.ielts.platform.business.identity.domain.RefreshTokenRecord;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Persistence boundary for opaque refresh tokens and their families. */
public interface RefreshTokenRepository {

    RefreshTokenRecord insert(RefreshTokenRecord token);

    Optional<RefreshTokenRecord> findByTokenHash(String tokenHash);

    /**
     * Atomic single-use rotation guarded by the unique index on token_hash.
     * Returns 1 only when this exact active row was consumed; 0 on concurrent reuse/expiry.
     */
    int consume(UUID tokenId, String tokenHash, UUID replacementId, Instant now);

    /** Revokes every still-active token in the family; returns the number of revoked rows. */
    int revokeFamily(UUID familyId, Instant now);

    /**
     * Revokes every still-active token of every family owned by the user; returns the number of
     * revoked rows. Used when an administrator suspends the account (D17): all sessions end
     * immediately so subsequent refreshes fail with TOKEN_REVOKED.
     */
    int revokeAllForUser(UUID userId, Instant now);
}
