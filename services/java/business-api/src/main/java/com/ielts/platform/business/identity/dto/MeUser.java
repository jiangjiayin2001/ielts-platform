package com.ielts.platform.business.identity.dto;

import java.util.UUID;

/** MeUser schema from contracts/openapi/platform.yaml. */
public record MeUser(
        UUID id,
        String email,
        String displayName,
        String status,
        String role,
        String timezone,
        String locale,
        String createdAt
) {
}
