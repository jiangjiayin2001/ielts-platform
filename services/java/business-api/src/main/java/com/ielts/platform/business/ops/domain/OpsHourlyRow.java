package com.ielts.platform.business.ops.domain;

/** One hourly bucket of the operations metrics series ({@code bucketStart} as SQL text). */
public record OpsHourlyRow(
        String bucketStart,
        long requests,
        long errors,
        long avgDurationMs
) {
}
