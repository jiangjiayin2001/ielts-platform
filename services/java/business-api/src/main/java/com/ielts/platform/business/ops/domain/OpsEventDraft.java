package com.ielts.platform.business.ops.domain;

import java.util.UUID;

/**
 * In-memory description of one operations event before it is turned into a persistable row.
 * The request filter builds a draft and hands it to the sink so tests can replace persistence
 * with a simple capture sink.
 */
public record OpsEventDraft(
        OpsEventType type,
        OpsEventLevel level,
        String source,
        UUID actorUserId,
        String actorRole,
        String httpMethod,
        String httpPath,
        Integer httpStatus,
        Integer durationMs,
        String traceId,
        String clientIp,
        String message,
        String detailJson
) {
}
