package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** Request body of {@code POST /api/v1/admin/question-sets} (T58). */
@JsonIgnoreProperties(ignoreUnknown = false)
public record CreateQuestionSetWithQuestionsRequest(
        String skill,
        String title,
        String level,
        String instructions,
        String passageText,
        String audioUrl,
        Integer durationSeconds,
        String topic,
        List<AdminQuestionBody> questions
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
