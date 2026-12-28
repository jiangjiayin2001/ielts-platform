package com.ielts.platform.business.ops.dto;

/** Connection-pool counters of the Business API Hikari pool. */
public record OpsDatabasePoolDto(
        int active,
        int idle,
        int total,
        int max,
        int waiting
) {
}
