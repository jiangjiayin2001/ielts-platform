package com.ielts.platform.business.practice.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** {@code questions.explanation_json} document; optional, hence nullable in the row. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record QuestionExplanation(String text) {
}
