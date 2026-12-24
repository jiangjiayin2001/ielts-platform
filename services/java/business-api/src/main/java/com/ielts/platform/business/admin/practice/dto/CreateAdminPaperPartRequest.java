package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** Request body of {@code POST /api/v1/admin/papers/{id}/parts}. */
@JsonIgnoreProperties(ignoreUnknown = false)
public record CreateAdminPaperPartRequest(
        String skill,
        Integer partOrder,
        String partLabel,
        String title,
        String level,
        String instructions,
        String passageText,
        String audioUrl,
        Integer durationSeconds,
        List<CreateAdminPaperQuestionRequest> questions
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
