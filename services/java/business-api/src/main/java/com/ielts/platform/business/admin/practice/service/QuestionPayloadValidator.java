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
 *       non-empty strings); other auto-graded types may omit {@code options}.</li>
 *   <li>{@code answer}: JSON object with {@code value} (non-empty string);
 *       {@code SINGLE_CHOICE} accepts either the option label ({@code A}, {@code B}, … within the
 *       number of options) or the exact text of one of the options;
 *       {@code TRUE_FALSE_NOT_GIVEN} allows only {@code TRUE}, {@code FALSE} or
 *       {@code NOT GIVEN}.</li>
 *   <li>{@code ESSAY}: content has {@code prompt} and optional {@code minWords} (integer 50-1000);
 *       {@code options} and an answer {@code value} are rejected because essays are not graded
 *       automatically ({@code answer} must be an empty object {@code {}}).</li>
 *   <li>{@code SPEAKING_PROMPT}: content has {@code prompt}, optional {@code part}
 *       ({@code PART1}/{@code PART2}/{@code PART3}) and optional {@code bulletPoints} (array of at
 *       most 5 non-empty strings); {@code answer} must be an empty object {@code {}}.</li>
 *   <li>{@code explanation}: optional; when present it must be a JSON object with
 *       {@code text} (non-empty string).</li>
 * </ul>
 */
final class QuestionPayloadValidator {

    private static final int MIN_SINGLE_CHOICE_OPTIONS = 2;
    private static final Set<String> TRUE_FALSE_NOT_GIVEN_VALUES =
            Set.of("TRUE", "FALSE", "NOT GIVEN");
    private static final int MIN_ESSAY_WORDS = 50;
    private static final int MAX_ESSAY_WORDS = 1000;
    private static final Set<String> SPEAKING_PARTS = Set.of("PART1", "PART2", "PART3");
    private static final int MAX_BULLET_POINTS = 5;

    private final ObjectMapper objectMapper;

    QuestionPayloadValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    void validate(QuestionType type, String contentJson, String answerJson, String explanationJson) {
        Map<String, Object> content = parseObject(contentJson, "content");
        requireNonBlankText(content.get("prompt"), "content.prompt");

        if (type == QuestionType.ESSAY) {
            validateEssayContent(content);
            requireEmptyAnswer(answerJson);
        } else if (type == QuestionType.SPEAKING_PROMPT) {
            validateSpeakingContent(content);
            requireEmptyAnswer(answerJson);
        } else {
            validateGradedPayload(type, content, answerJson);
        }

        if (explanationJson != null && !explanationJson.isBlank()) {
            Object parsed = parseJson(explanationJson, "explanation");
            if (parsed != null) {
                Map<String, Object> explanation = requireObject(parsed, "explanation");
                requireNonBlankText(explanation.get("text"), "explanation.text");
            }
        }
    }

    private void validateGradedPayload(QuestionType type, Map<String, Object> content, String answerJson) {
        List<String> options = parseOptions(content.get("options"), type);

        Map<String, Object> answer = parseObject(answerJson, "answer");
        String answerValue = requireNonBlankText(answer.get("value"), "answer.value");
        if (type == QuestionType.SINGLE_CHOICE) {
            // 单选答案允许两种等价写法：选项标签（A/B/C…，学员端回传的就是这个）或选项原文
            // （早期种子数据用 TRUE/FALSE/NOT GIVEN 这类文本）。两者都指向同一个选项即可。
            boolean knownOptionText = options != null && options.contains(answerValue);
            boolean optionLabel = options != null && isOptionLabel(answerValue, options.size());
            if (!knownOptionText && !optionLabel) {
                throw AuthException.validation("answer.value",
                        "Must be the option label (A, B, C...) or exactly one of the content options.");
            }
        } else if (type == QuestionType.TRUE_FALSE_NOT_GIVEN
                && !TRUE_FALSE_NOT_GIVEN_VALUES.contains(answerValue)) {
            throw AuthException.validation("answer.value", "Must be TRUE, FALSE or NOT GIVEN.");
        }
    }

    /** ESSAY: prompt + optional minWords 50-1000; no options and no graded answer. */
    private static void validateEssayContent(Map<String, Object> content) {
        if (content.get("options") != null) {
            throw AuthException.validation("content.options", "Must be omitted for ESSAY questions.");
        }
        Object rawMinWords = content.get("minWords");
        if (rawMinWords == null) {
            return;
        }
        if (!(rawMinWords instanceof Integer minWords)
                || minWords < MIN_ESSAY_WORDS || minWords > MAX_ESSAY_WORDS) {
            throw AuthException.validation("content.minWords",
                    "Must be an integer between 50 and 1000.");
        }
    }

    /**
     * SPEAKING_PROMPT: prompt + optional part (PART1/PART2/PART3) + optional bulletPoints (at most
     * 5 non-empty strings); no options and no graded answer.
     */
    private static void validateSpeakingContent(Map<String, Object> content) {
        if (content.get("options") != null) {
            throw AuthException.validation("content.options",
                    "Must be omitted for SPEAKING_PROMPT questions.");
        }
        Object rawPart = content.get("part");
        if (rawPart != null
                && (!(rawPart instanceof String part) || !SPEAKING_PARTS.contains(part))) {
            throw AuthException.validation("content.part", "Must be PART1, PART2 or PART3.");
        }
        Object rawBulletPoints = content.get("bulletPoints");
        if (rawBulletPoints == null) {
            return;
        }
        if (!(rawBulletPoints instanceof List<?> list) || list.size() > MAX_BULLET_POINTS) {
            throw AuthException.validation("content.bulletPoints",
                    "Must be an array of at most 5 non-empty strings.");
        }
        for (Object item : list) {
            if (!(item instanceof String text) || text.isBlank()) {
                throw AuthException.validation("content.bulletPoints",
                        "Must be an array of at most 5 non-empty strings.");
            }
        }
    }

    /** Non-graded types have no standard answer: the stored document must be an empty object. */
    private void requireEmptyAnswer(String answerJson) {
        Map<String, Object> answer = parseObject(answerJson, "answer");
        if (answer.get("value") != null) {
            throw AuthException.validation("answer.value",
                    "Must be omitted for non-graded question types.");
        }
    }

    private static boolean isOptionLabel(String value, int optionCount) {
        if (value.length() != 1) {
            return false;
        }
        char letter = Character.toUpperCase(value.charAt(0));
        return letter >= 'A' && letter - 'A' < optionCount;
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
