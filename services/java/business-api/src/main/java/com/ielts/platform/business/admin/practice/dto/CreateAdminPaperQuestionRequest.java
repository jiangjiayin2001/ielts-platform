package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * One question inside {@code CreateAdminPaperPartRequest}: global number (1..40), type and the
 * three JSON documents validated exactly like the question-bank append endpoint.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record CreateAdminPaperQuestionRequest(
        Integer number,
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
