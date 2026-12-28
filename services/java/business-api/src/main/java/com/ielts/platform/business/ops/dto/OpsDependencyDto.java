package com.ielts.platform.business.ops.dto;

/**
 * One outbound dependency of the Business API, currently only the writing AI service. Status is
 * UP when the probe answered quickly, DEGRADED when it answered slowly (still healthy), DOWN when
 * the call failed; {@code detail} never contains the base URL, only the verdict and the latency.
 */
public record OpsDependencyDto(
        String name,
        String status,
        long latencyMs,
        String detail
) {
}
