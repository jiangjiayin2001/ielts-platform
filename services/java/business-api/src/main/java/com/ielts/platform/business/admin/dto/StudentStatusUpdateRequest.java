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
 *
 * <p>{@code expectedStatus} is the optional optimistic concurrency guard (T13 / D19). When
 * provided the stored status must equal it, otherwise the request fails with 409
 * STUDENT_STATUS_CONFLICT (even if the student is already in the target status). It must
 * differ from {@code status} (400 otherwise); absent or null keeps the legacy unconditional
 * behaviour, where the target status already being stored is an idempotent 200.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record StudentStatusUpdateRequest(
        @NotNull
        StudentStatus status,

        @Size(max = 200)
        String reason,

        StudentStatus expectedStatus
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
