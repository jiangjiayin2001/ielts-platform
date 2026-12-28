package com.ielts.platform.business.ops.domain;

import java.time.LocalDateTime;

/**
 * One selected row of {@code ops_events}. {@code createdAt} is the UTC {@link LocalDateTime}
 * stored by {@code DATETIME(3)} and {@code detailJson} stays text until the service parses it.
 */
public record OpsEventRow(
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
