package com.ielts.platform.business.ops.dto;

import java.util.Map;

/**
 * One operations event plus its parsed {@code detail_json} object ({@code null} when absent
 * or unparsable).
 */
public record OpsEventDetailDto(
        String eventId,
        String occurredAt,
        String level,
        String eventType,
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
        Map<String, Object> detail
) {
}
