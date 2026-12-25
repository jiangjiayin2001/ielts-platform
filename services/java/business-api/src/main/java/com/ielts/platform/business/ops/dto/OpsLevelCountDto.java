package com.ielts.platform.business.ops.dto;

/** Count of events at one severity level. */
public record OpsLevelCountDto(
        String level,
        long count
) {
}
