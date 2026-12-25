package com.ielts.platform.business.ops.dto;

import java.util.List;

/** Data payload of {@code GET /api/v1/ops/metrics}. */
public record OpsMetricsDto(
        int windowHours,
        String generatedAt,
        OpsMetricsTotalsDto totals,
        List<OpsLevelCountDto> levels,
        List<OpsSeriesPointDto> series,
        List<OpsSlowPathDto> slowestPaths,
        List<OpsErrorPathDto> errorPaths,
        List<OpsTypeCountDto> eventTypeCounts
) {
}
