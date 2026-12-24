package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Size;

/**
 * Request body of {@code POST /api/v1/admin/papers}. Enum values arrive as strings so the service
 * can return the shared {@code VALIDATION_ERROR} with a field-level reason. {@code sourceLabel} is
 * the optional provenance label (free text, at most 120 characters).
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record CreateAdminPaperRequest(
        String title,
        String module,
        String licenseStatus,
        String description,
        @Size(max = 120) String sourceLabel
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
