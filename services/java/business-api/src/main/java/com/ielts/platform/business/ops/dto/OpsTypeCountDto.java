package com.ielts.platform.business.ops.dto;

/** Count of events of one event type. */
public record OpsTypeCountDto(
        String eventType,
        long count
) {
}
