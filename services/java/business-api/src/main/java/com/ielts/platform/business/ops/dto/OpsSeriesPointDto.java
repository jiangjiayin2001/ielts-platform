package com.ielts.platform.business.ops.dto;

/** One hourly point of the metrics series; empty buckets are filled with zeros. */
public record OpsSeriesPointDto(
        String bucketStart,
        long requests,
        long errors,
        long avgDurationMs
) {
}
