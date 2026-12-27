package com.ielts.platform.business.ops.dto;

/** Table-level counters of {@code GET /api/v1/ops/health}. */
public record OpsHealthCountersDto(
        long eventsTotal,
        long eventsToday,
        String oldestEventAt,
        int retentionDays
) {
}
