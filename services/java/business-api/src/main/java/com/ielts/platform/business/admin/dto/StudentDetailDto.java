package com.ielts.platform.business.admin.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Frozen {@code StudentDetail} schema. {@code lastLoginAt} is omitted while null; no raw email,
 * password hash or token value exists on this DTO.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StudentDetailDto(
        String id,
        String emailMasked,
        String displayName,
        String status,
        String role,
        String timezone,
        String locale,
        String createdAt,
        String lastLoginAt,
        int activeSessionCount
) {
}
