package com.ielts.platform.business.identity.dto;

import java.util.UUID;

/** UserSummary schema from contracts/openapi/platform.yaml. */
public record UserSummary(
        UUID id,
        String email,
        String displayName,
        String status,
        String role,
        String createdAt
) {
}
