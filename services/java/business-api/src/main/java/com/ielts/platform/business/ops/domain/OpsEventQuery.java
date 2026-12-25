package com.ielts.platform.business.ops.domain;

import java.time.Instant;
import java.util.Set;

/**
 * Validated filter and pagination of {@code GET /api/v1/ops/events}.
 *
 * <p>{@code keyword} holds the already-escaped LIKE contains pattern produced by
 * {@code LikePattern.containsPattern} (null when no keyword filter is active). {@code page}
 * is 1-based and {@link #offset()} converts it to a row offset.
 */
public record OpsEventQuery(
        Set<OpsEventLevel> levels,
        Set<OpsEventType> types,
        String keyword,
        Instant from,
        Instant to,
        int page,
        int pageSize
) {

    /** Zero-based row offset derived from the 1-based page number. */
    public long offset() {
        return (long) (page - 1) * pageSize;
    }
}
