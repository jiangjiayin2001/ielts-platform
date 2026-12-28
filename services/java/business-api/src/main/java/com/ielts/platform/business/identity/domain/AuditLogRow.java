package com.ielts.platform.business.identity.domain;

import java.time.LocalDateTime;

/**
 * Read model of one {@code audit_logs} row joined with the actor and target e-mail addresses
 * (operations audit trail, T98). Only the columns already stored by {@link AuditEntry} are
 * selected; passwords, hashes and tokens never reach this model.
 */
public record AuditLogRow(
        String id,
        String actorUserId,
        String actorEmail,
        String actorRole,
        String action,
        String targetUserId,
        String targetEmail,
        String result,
        String ipAddress,
        String traceId,
        String note,
        LocalDateTime createdAt
) {
}
