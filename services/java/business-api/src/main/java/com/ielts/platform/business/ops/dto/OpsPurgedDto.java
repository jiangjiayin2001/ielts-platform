package com.ielts.platform.business.ops.dto;

/** Result of {@code DELETE /api/v1/ops/events}: deleted row count and the applied cutoff. */
public record OpsPurgedDto(
        long deleted,
        String cutoffAt
) {
}
