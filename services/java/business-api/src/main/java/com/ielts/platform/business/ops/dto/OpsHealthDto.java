package com.ielts.platform.business.ops.dto;

import java.util.List;

/** Data payload of {@code GET /api/v1/ops/health}. */
public record OpsHealthDto(
        String status,
        String generatedAt,
        List<OpsHealthComponentDto> components,
        OpsHealthCountersDto counters
) {
}
