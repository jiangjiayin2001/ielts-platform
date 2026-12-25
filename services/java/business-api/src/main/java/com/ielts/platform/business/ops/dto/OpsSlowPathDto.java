package com.ielts.platform.business.ops.dto;

/** One slowest endpoint group of the metrics window. */
public record OpsSlowPathDto(
        String method,
        String path,
        long count,
        long avgDurationMs,
        long maxDurationMs,
        long errorCount
) {
}
