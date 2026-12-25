package com.ielts.platform.business.ops.dto;

/** Per-level counts under the current filter, ignoring pagination. */
public record OpsEventCountsDto(
        long info,
        long warn,
        long error,
        long total
) {
}
