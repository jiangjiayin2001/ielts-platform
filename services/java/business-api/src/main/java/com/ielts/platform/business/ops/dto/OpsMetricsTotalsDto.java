package com.ielts.platform.business.ops.dto;

/** Aggregate totals of one metrics window. */
public record OpsMetricsTotalsDto(
        long requests,
        long errors,
        double errorRate,
        long slowRequests,
        long avgDurationMs,
        long p95DurationMs
) {
}
