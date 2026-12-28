package com.ielts.platform.business.ops.dto;

/**
 * Runtime section of {@code GET /api/v1/ops/system}: JVM, OS and process facts of the Business
 * API instance that answered the request. Sizes are bytes; {@code systemLoadAverage} is null on
 * platforms that do not expose it.
 */
public record OpsRuntimeDto(
        String appVersion,
        String javaVersion,
        String javaVendor,
        String springBootVersion,
        String startedAt,
        long uptimeSeconds,
        String osName,
        String osArch,
        int processors,
        long heapUsedBytes,
        long heapMaxBytes,
        long nonHeapUsedBytes,
        int liveThreads,
        int peakThreads,
        Double systemLoadAverage
) {
}
