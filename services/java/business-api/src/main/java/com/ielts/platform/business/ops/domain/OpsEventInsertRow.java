package com.ielts.platform.business.ops.domain;

import java.time.LocalDateTime;

/**
 * One row of {@code ops_events}. Field names map one-to-one to the table columns; identifiers are
 * carried as {@code String} because the table stores {@code CHAR(36)} and JSON stays text.
 */
public record OpsEventInsertRow(
        String id,
        String eventType,
        String level,
        String source,
        String actorUserId,
        String actorRole,
        String httpMethod,
        String httpPath,
        Integer httpStatus,
        Integer durationMs,
        String traceId,
        String clientIp,
        String message,
        String detailJson,
        LocalDateTime createdAt
) {
}
