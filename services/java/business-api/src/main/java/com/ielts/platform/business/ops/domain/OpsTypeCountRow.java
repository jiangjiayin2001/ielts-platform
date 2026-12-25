package com.ielts.platform.business.ops.domain;

/** Grouped count of operations events by event type. */
public record OpsTypeCountRow(
        String eventType,
        long count
) {
}
