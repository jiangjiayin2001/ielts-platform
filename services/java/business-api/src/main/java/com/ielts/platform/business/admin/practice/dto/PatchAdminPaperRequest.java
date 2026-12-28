package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Size;

/**
 * Request body of {@code PATCH /api/v1/admin/papers/{id}}: only the five classification fields
 * are accepted; absent or null fields keep their stored value. Unknown properties are rejected.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record PatchAdminPaperRequest(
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
