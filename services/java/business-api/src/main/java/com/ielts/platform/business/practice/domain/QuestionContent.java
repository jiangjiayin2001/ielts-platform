package com.ielts.platform.business.practice.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * {@code questions.content_json} document. {@code options} is empty for free-text question types.
 * Unknown properties are ignored so content can gain fields without breaking old API nodes.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record QuestionContent(String prompt, List<String> options) {

    public QuestionContent {
        options = options == null ? List.of() : List.copyOf(options);
    }
}
