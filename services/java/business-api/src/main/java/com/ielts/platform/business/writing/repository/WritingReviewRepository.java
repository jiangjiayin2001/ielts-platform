package com.ielts.platform.business.writing.repository;

import com.ielts.platform.business.writing.domain.WritingReviewRow;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port of the writing-review slice (T39). Every learner-facing lookup takes the user
 * id explicitly so ownership is never inferred from request parameters alone, and the worker's
 * state transitions are conditional updates that report how many rows were affected.
 */
public interface WritingReviewRepository {

    void insert(WritingReviewRow row);

    Optional<WritingReviewRow> findByIdAndUserId(UUID id, UUID userId);

    Optional<WritingReviewRow> findByUserHashAndVersion(UUID userId, String essayHash, int version);

    /** Newest-first reviews of one learner, bounded by {@code limit}. */
    List<WritingReviewRow> findRecentByUserId(UUID userId, int limit);

    /**
     * Completed review of the same version chain and version number; used for the comparison with
     * the previous version. The root itself stores {@code root_id = NULL}, hence the OR condition.
     */
    Optional<WritingReviewRow> findCompletedByRootAndVersion(UUID userId, UUID rootId, int version);

    /** PENDING tasks whose backoff time has elapsed, oldest first. */
    List<WritingReviewRow> findPending(Instant now, int limit);

    /** Conditional claim: only a PENDING row becomes PROCESSING; returns 1 when claimed. */
    int claimPending(UUID id, Instant now);

    int markCompleted(
            UUID id,
            String reportJson,
            String modelId,
            String rubricVersion,
            Instant completedAt
    );

    int markRetry(UUID id, Instant nextAttemptAt, Instant updatedAt);

    int markFailed(UUID id, String errorMessage, Instant updatedAt);
}
