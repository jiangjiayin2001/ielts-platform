package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Request body of {@code POST /api/v1/admin/practice/question-sets}.
 *
 * <p>Enum values arrive as strings so the service can return the shared {@code VALIDATION_ERROR}
 * with a field-level reason instead of a raw deserialization message. {@code audioUrl} is the
 * optional relative address of a self-made listening audio file (no binary upload here).
 *
 * <p>T45 question-set library fields are all optional and share the PATCH validation rules:
 * {@code partLabel} (<=32), {@code instructions} (<=1000), {@code passageText} (<=20000),
 * {@code scene} (<=32), {@code difficulty} (EASY|MEDIUM|HARD), {@code sortOrder} (0-9999,
 * default 0), {@code published} (boolean, default true) and {@code sourceLabel} (<=64, blank
 * means "follow the parent exam paper").
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record CreateQuestionSetRequest(
        String title,
        String skill,
        String level,
        String licenseStatus,
        String audioUrl,
        String partLabel,
        String instructions,
        String passageText,
        String scene,
        String difficulty,
        Integer sortOrder,
        Boolean published,
        String sourceLabel
) {
    public CreateQuestionSetRequest(String title, String skill, String level, String licenseStatus) {
        this(title, skill, level, licenseStatus, null, null, null, null, null, null, null, null, null);
    }

    public CreateQuestionSetRequest(
            String title,
            String skill,
            String level,
            String licenseStatus,
            String audioUrl
    ) {
        this(title, skill, level, licenseStatus, audioUrl, null, null, null, null, null, null, null, null);
    }

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
