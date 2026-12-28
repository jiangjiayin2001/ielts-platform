package com.ielts.platform.business.identity.domain;

import java.time.Instant;

/**
 * Filters of the operations audit trail query (T98). Patterns are already escaped LIKE patterns
 * (built with {@code LikePattern}), the time window is half-open on {@code [from, to]} and
 * paging is 1-based like the rest of the operations console.
 */
public record AuditLogQuery(
        String actorRole,
        String actionPattern,
        String result,
        String keywordPattern,
        Instant from,
        Instant to,
        int page,
        int pageSize
) {

    public long offset() {
        return (long) (page - 1) * pageSize;
    }
}
