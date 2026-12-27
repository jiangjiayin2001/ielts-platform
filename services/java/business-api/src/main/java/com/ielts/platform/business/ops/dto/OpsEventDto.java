package com.ielts.platform.business.ops.dto;

/**
 * One operations event as shown in the OPS console. Nullable columns stay present as JSON
 * null so the contract can declare them required-and-nullable.
 */
public record OpsEventDto(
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
        String message
) {
}
