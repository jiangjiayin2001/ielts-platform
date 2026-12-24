package com.ielts.platform.business.practice.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * {@code questions.content_json} document.
 *
 * <p>{@code options} is empty for free-text question types. {@code minWords} is only meaningful for
 * {@code ESSAY}, {@code part} and {@code bulletPoints} only for {@code SPEAKING_PROMPT}. Unknown
 * properties are ignored so content can gain fields without breaking old API nodes.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record QuestionContent(
        String prompt,
        List<String> options,
        Integer minWords,
        String part,
        List<String> bulletPoints
) {

    public QuestionContent {
        options = options == null ? List.of() : List.copyOf(options);
        bulletPoints = bulletPoints == null ? List.of() : List.copyOf(bulletPoints);
    }
}
