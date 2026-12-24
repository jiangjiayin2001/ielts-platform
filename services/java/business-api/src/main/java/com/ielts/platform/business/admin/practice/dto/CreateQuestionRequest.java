package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Request body of {@code POST /api/v1/admin/practice/question-sets/{id}/questions}. */
@JsonIgnoreProperties(ignoreUnknown = false)
public record CreateQuestionRequest(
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
