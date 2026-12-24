package com.ielts.platform.business.admin.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ielts.platform.business.admin.domain.StudentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Frozen {@code StudentStatusUpdateRequest}. Unknown properties are rejected with 400; the
 * {@code reason} rules (required when SUSPENDED, ignored when ACTIVE) are enforced by the
 * service so the failure is audited before the error is returned.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record StudentStatusUpdateRequest(
        @NotNull
        StudentStatus status,

        @Size(max = 200)
        String reason
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
