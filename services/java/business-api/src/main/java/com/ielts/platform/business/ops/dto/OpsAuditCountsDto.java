package com.ielts.platform.business.ops.dto;

/** Success/failure split of the filtered audit trail ({@code counts} of the list payload). */
public record OpsAuditCountsDto(
        long success,
        long failure,
        long total
) {
}
