package com.ielts.platform.business.ops.dto;

/**
 * One row of the operations audit trail ({@code GET /api/v1/ops/audit}, T98). The same shape is
 * returned by the detail endpoint; {@code actorEmail} / {@code targetEmail} are best-effort and
 * stay null when the account no longer exists.
 */
public record OpsAuditItemDto(
        String id,
        String occurredAt,
        String actorUserId,
        String actorEmail,
        String actorRole,
        String action,
        String targetUserId,
        String targetEmail,
        String result,
        String ipAddress,
        String traceId,
        String note
) {
}
