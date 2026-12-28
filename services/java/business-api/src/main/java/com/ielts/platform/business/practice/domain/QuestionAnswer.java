package com.ielts.platform.business.practice.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * {@code questions.answer_json} / {@code practice_answers.answer_json} document.
 *
 * <p>Two shapes are accepted on read so legacy data keeps working: {@code {"value":"..."}} for
 * single-value types (single choice, verdicts, matching, short answer, essay / speaking text) and
 * {@code {"values":[...]}} for multi-value types (multiple answer, completion blanks). Only the
 * non-empty shape is written back.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record QuestionAnswer(String value, List<String> values) {

    public QuestionAnswer {
        values = values == null ? List.of() : List.copyOf(values);
    }

    /** Legacy single-value shape. */
    public QuestionAnswer(String value) {
        this(value, List.of());
    }

    public boolean isEmpty() {
        return (value == null || value.isBlank()) && values.isEmpty();
    }
}
