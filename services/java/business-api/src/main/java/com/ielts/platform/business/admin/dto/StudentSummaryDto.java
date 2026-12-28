package com.ielts.platform.business.admin.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Frozen {@code StudentSummary} schema. {@code lastLoginAt} is omitted while null. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StudentSummaryDto(
        String id,
        String emailMasked,
        String displayName,
        String status,
        String role,
        String createdAt,
        String lastLoginAt
) {
}
