package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Request body of
 * {@code PATCH /api/v1/admin/practice/question-sets/{questionSetId}/questions/{questionId}}.
 *
 * <p>Same shape as {@link CreateQuestionRequest}, except {@code type} may be omitted (or null) to
 * keep the stored question type. When present it must be a valid {@code QuestionType}; validation
 * of {@code content} / {@code answer} / {@code explanation} runs against the merged type.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record PatchQuestionRequest(
        String type,
        String content,
        String answer,
        String explanation
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
