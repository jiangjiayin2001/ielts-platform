package com.ielts.platform.business.ops.domain;

/** One aggregated slow endpoint ({@code http_method}, {@code http_path}) of the metrics window. */
public record OpsSlowPathRow(
        String method,
        String path,
        long count,
        long avgDurationMs,
        long maxDurationMs,
        long errorCount
) {
}
