package com.ielts.platform.business.identity.domain;

import java.time.Instant;
import java.util.UUID;

/** Safe-to-store audit record: no password, hash, token, or secret fields. */
public record AuditEntry(
        UUID id,
        UUID actorUserId,
        String actorRole,
        String action,
        UUID targetUserId,
        String result,
        String ipAddress,
        String traceId,
        String note,
        Instant createdAt
) {
    public static final String RESULT_SUCCESS = "SUCCESS";
    public static final String RESULT_FAILURE = "FAILURE";
}
