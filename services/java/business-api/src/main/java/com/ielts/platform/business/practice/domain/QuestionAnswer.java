package com.ielts.platform.business.practice.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * {@code questions.answer_json} / {@code practice_answers.answer_json} document. A single
 * {@code value} keeps option keys, TRUE/FALSE/NOT_GIVEN verdicts and short answers in one shape.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record QuestionAnswer(String value) {
}
