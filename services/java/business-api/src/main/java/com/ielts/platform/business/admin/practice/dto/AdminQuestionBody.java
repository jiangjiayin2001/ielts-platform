package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ielts.platform.business.practice.domain.QuestionAnswer;
import com.ielts.platform.business.practice.domain.QuestionContent;
import com.ielts.platform.business.practice.domain.QuestionExplanation;

/**
 * One question as accepted by the administrator question-set / paper endpoints (T58).
 *
 * <p>{@code content}, {@code answer} and {@code explanation} reuse the persisted
 * {@link QuestionContent} / {@link QuestionAnswer} / {@link QuestionExplanation} documents so the
 * API shape is identical to the JSON stored in {@code questions}. {@code number} is optional on
 * create (the service appends to the end) and optional on PATCH (keeps the current number).
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record AdminQuestionBody(
        Integer number,
        String type,
        QuestionContent content,
        QuestionAnswer answer,
        QuestionExplanation explanation
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
