package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Request body of {@code POST /api/v1/admin/practice/question-sets}.
 *
 * <p>Enum values arrive as strings so the service can return the shared {@code VALIDATION_ERROR}
 * with a field-level reason instead of a raw deserialization message. {@code audioUrl} is the
 * optional relative address of a self-made listening audio file (no binary upload here).
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record CreateQuestionSetRequest(
        String title,
        String skill,
        String level,
        String licenseStatus,
        String audioUrl
) {
    public CreateQuestionSetRequest(String title, String skill, String level, String licenseStatus) {
        this(title, skill, level, licenseStatus, null);
    }

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
