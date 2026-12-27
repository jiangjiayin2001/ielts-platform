package com.ielts.platform.business.ops.dto;

/** One health component of {@code GET /api/v1/ops/health}. */
public record OpsHealthComponentDto(
        String name,
        String status,
        String detail
) {
}
