package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.practice.domain.QuestionType;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Structural validation of the JSON payloads written to {@code questions}. Every failure is a
 * 400 {@code VALIDATION_ERROR} with a field-level detail so malformed content is rejected at the
 * admin boundary instead of surfacing as 500 {@code PRACTICE_DATA_CORRUPT} during learner practice.
 *
 * <p>Rules:
 * <ul>
 *   <li>{@code content}: JSON object with {@code prompt} (non-empty string);
 *       {@code SINGLE_CHOICE} additionally requires {@code options} (array of at least 2
 *       non-empty strings); other question types may omit {@code options}.</li>
 *   <li>{@code answer}: JSON object with {@code value} (non-empty string);
 *       {@code SINGLE_CHOICE} requires that value to equal one of the question's options;
 *       {@code TRUE_FALSE_NOT_GIVEN} allows only {@code TRUE}, {@code FALSE} or
 *       {@code NOT GIVEN}.</li>
 *   <li>{@code explanation}: optional; when present it must be a JSON object with
 *       {@code text} (non-empty string).</li>
 * </ul>
 */
final class QuestionPayloadValidator {

    private static final int MIN_SINGLE_CHOICE_OPTIONS = 2;
    private static final Set<String> TRUE_FALSE_NOT_GIVEN_VALUES =
            Set.of("TRUE", "FALSE", "NOT GIVEN");

    private final ObjectMapper objectMapper;

    QuestionPayloadValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    void validate(QuestionType type, String contentJson, String answerJson, String explanationJson) {
        Map<String, Object> content = parseObject(contentJson, "content");
        requireNonBlankText(content.get("prompt"), "content.prompt");
        List<String> options = parseOptions(content.get("options"), type);

        Map<String, Object> answer = parseObject(answerJson, "answer");
        String answerValue = requireNonBlankText(answer.get("value"), "answer.value");
        if (type == QuestionType.SINGLE_CHOICE) {
            if (options == null || !options.contains(answerValue)) {
                throw AuthException.validation("answer.value", "Must match one of the content options.");
            }
        } else if (type == QuestionType.TRUE_FALSE_NOT_GIVEN
                && !TRUE_FALSE_NOT_GIVEN_VALUES.contains(answerValue)) {
            throw AuthException.validation("answer.value", "Must be TRUE, FALSE or NOT GIVEN.");
        }

        if (explanationJson != null && !explanationJson.isBlank()) {
            Object parsed = parseJson(explanationJson, "explanation");
            if (parsed != null) {
                Map<String, Object> explanation = requireObject(parsed, "explanation");
                requireNonBlankText(explanation.get("text"), "explanation.text");
            }
        }
    }

    private List<String> parseOptions(Object raw, QuestionType type) {
        if (raw == null) {
            if (type == QuestionType.SINGLE_CHOICE) {
                throw AuthException.validation("content.options",
                        "Must be an array of at least 2 non-empty strings.");
            }
            return null;
        }
        if (!(raw instanceof List<?> list)) {
            throw AuthException.validation("content.options", "Must be an array of strings.");
        }
        if (type == QuestionType.SINGLE_CHOICE && list.size() < MIN_SINGLE_CHOICE_OPTIONS) {
            throw AuthException.validation("content.options",
                    "Must contain at least 2 non-empty strings.");
        }
        List<String> options = new ArrayList<>(list.size());
        for (Object item : list) {
            if (!(item instanceof String text) || text.isBlank()) {
                throw AuthException.validation("content.options", "Must contain only non-empty strings.");
            }
            options.add(text);
        }
        return options;
    }

    private Map<String, Object> parseObject(String raw, String field) {
        return requireObject(parseJson(raw, field), field);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> requireObject(Object parsed, String field) {
        if (!(parsed instanceof Map<?, ?> map)) {
            throw AuthException.validation(field, "Must be a JSON object.");
        }
        return (Map<String, Object>) map;
    }

    private static String requireNonBlankText(Object value, String field) {
        if (!(value instanceof String text) || text.isBlank()) {
            throw AuthException.validation(field, "Must be a non-empty string.");
        }
        return text;
    }

    private Object parseJson(String raw, String field) {
        try {
            return objectMapper.readValue(raw, Object.class);
        } catch (JacksonException ex) {
            throw AuthException.validation(field, "Must be valid JSON.");
        }
    }
}
