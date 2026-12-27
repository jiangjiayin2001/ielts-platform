package com.ielts.platform.business.ops.domain;

/** Grouped count of operations events by level. */
public record OpsLevelCountRow(
        String level,
        long count
) {
}
