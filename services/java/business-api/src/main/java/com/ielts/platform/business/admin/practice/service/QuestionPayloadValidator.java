package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.practice.domain.MatchingPool;
import com.ielts.platform.business.practice.domain.QuestionType;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Structural validation of the JSON payloads written to {@code questions}. Every failure is a
 * 400 {@code VALIDATION_ERROR} with a field-level detail so malformed content is rejected at the
 * admin boundary instead of surfacing as 500 {@code PRACTICE_DATA_CORRUPT} during learner practice.
 *
 * <p>Rules:
 * <ul>
 *   <li>{@code content}: JSON object with {@code prompt} (non-empty string);
 *       {@code SINGLE_CHOICE} additionally requires {@code options} (array of at least 2
 *       non-empty strings); other auto-graded types may omit {@code options} unless noted.</li>
 *   <li>{@code answer}: JSON object with {@code value} (non-empty string) for single-value types,
 *       or {@code values} (array of non-empty strings) for {@code MULTIPLE_ANSWER} and
 *       {@code COMPLETION}; {@code SINGLE_CHOICE} accepts either the option label ({@code A},
 *       {@code B}, … within the number of options) or the exact text of one of the options;
 *       {@code TRUE_FALSE_NOT_GIVEN} allows only {@code TRUE}, {@code FALSE} or
 *       {@code NOT GIVEN}; {@code YES_NO_NOT_GIVEN} allows only {@code YES}, {@code NO} or
 *       {@code NOT GIVEN}.</li>
 *   <li>{@code MULTIPLE_ANSWER}: {@code options} has at least 3 entries; {@code answer.values}
 *       has 2 to 4 entries, each an option label or option text.</li>
 *   <li>{@code MATCHING}: {@code content.pool} is a non-empty array of non-empty strings;
 *       {@code answer.value} is one of the pool keys (see {@link MatchingPool}).</li>
 *   <li>{@code COMPLETION}: {@code content.prompt} contains {@code {{1}}}..{@code {{n}}}
 *       placeholders where {@code n = content.blankCount} (default 1), and
 *       {@code answer.values} has exactly {@code n} non-empty entries.</li>
 *   <li>{@code ESSAY}: content has {@code prompt} and optional {@code minWords} (integer 50-1000);
 *       {@code options} and an answer {@code value} are rejected because essays are not graded
 *       automatically ({@code answer} must be an empty object {@code {}}).</li>
 *   <li>{@code SPEAKING_PROMPT}: content has {@code prompt}, optional {@code part}
 *       ({@code PART1}/{@code PART2}/{@code PART3}) and optional {@code bulletPoints} (array of at
 *       most 5 non-empty strings); {@code answer} must be an empty object {@code {}}.</li>
 *   <li>Optional T30 content fields: {@code number} (>=1), group strings, {@code sharedText},
 *       {@code imageUrl}, {@code pool} and {@code blankCount} (1-20) are type-checked when
 *       present.</li>
 *   <li>{@code explanation}: optional; when present it must be a JSON object with
 *       {@code text} (non-empty string).</li>
 * </ul>
 */
final class QuestionPayloadValidator {

    private static final int MIN_SINGLE_CHOICE_OPTIONS = 2;
    private static final int MIN_MULTIPLE_ANSWER_OPTIONS = 3;
    private static final int MIN_MULTIPLE_ANSWER_VALUES = 1;
    private static final int MAX_MULTIPLE_ANSWER_VALUES = 40;
    private static final Set<String> TRUE_FALSE_NOT_GIVEN_VALUES =
            Set.of("TRUE", "FALSE", "NOT GIVEN");
    private static final Set<String> YES_NO_NOT_GIVEN_VALUES =
            Set.of("YES", "NO", "NOT GIVEN");
    private static final int MIN_ESSAY_WORDS = 50;
    private static final int MAX_ESSAY_WORDS = 1000;
    private static final Set<String> SPEAKING_PARTS = Set.of("PART1", "PART2", "PART3");
    private static final int MAX_BULLET_POINTS = 5;
    private static final int MAX_POOL_ENTRIES = 40;
    private static final int MIN_BLANK_COUNT = 1;
    private static final int MAX_BLANK_COUNT = 20;
    private static final Pattern COMPLETION_PLACEHOLDER = Pattern.compile("\\{\\{(\\d+)}}");

    private final ObjectMapper objectMapper;

    QuestionPayloadValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    void validate(QuestionType type, String contentJson, String answerJson, String explanationJson) {
        Map<String, Object> content = parseObject(contentJson, "content");
        String prompt = requireNonBlankText(content.get("prompt"), "content.prompt");
        validateSharedContentFields(content);

        if (type == QuestionType.ESSAY) {
            validateEssayContent(content);
            requireEmptyAnswer(answerJson);
        } else if (type == QuestionType.SPEAKING_PROMPT) {
            validateSpeakingContent(content);
            requireEmptyAnswer(answerJson);
        } else {
            validateGradedPayload(type, content, prompt, answerJson);
        }

        if (explanationJson != null && !explanationJson.isBlank()) {
            Object parsed = parseJson(explanationJson, "explanation");
            if (parsed != null) {
                Map<String, Object> explanation = requireObject(parsed, "explanation");
                requireNonBlankText(explanation.get("text"), "explanation.text");
            }
        }
    }

    private void validateGradedPayload(
            QuestionType type,
            Map<String, Object> content,
            String prompt,
            String answerJson
    ) {
        List<String> options = parseOptions(content.get("options"), type);
        Map<String, Object> answer = parseObject(answerJson, "answer");

        if (type == QuestionType.MULTIPLE_ANSWER) {
            rejectAnswerValue(answer);
            List<String> values = requireAnswerValues(
                    answer, MIN_MULTIPLE_ANSWER_VALUES, MAX_MULTIPLE_ANSWER_VALUES,
                    "Must contain between 1 and 40 non-empty strings.");
            for (String value : values) {
                if (!isKnownOption(value, options)) {
                    throw AuthException.validation("answer.values",
                            "Must contain only option labels (A, B, C...) or exact option texts.");
                }
            }
            return;
        }
        if (type == QuestionType.COMPLETION) {
            rejectAnswerValue(answer);
            int blankCount = validateCompletionPlaceholders(prompt, content);
            requireAnswerValues(answer, blankCount, blankCount,
                    "Must contain exactly one non-empty string per blank (" + blankCount + ").");
            return;
        }
        if (type == QuestionType.MATCHING) {
            List<String> pool = requireMatchingPool(content);
            String answerValue = requireNonBlankText(answer.get("value"), "answer.value");
            if (!MatchingPool.containsKey(pool, answerValue)) {
                throw AuthException.validation("answer.value",
                        "Must be one of the content pool keys.");
            }
            return;
        }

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
        } else if (type == QuestionType.YES_NO_NOT_GIVEN
                && !YES_NO_NOT_GIVEN_VALUES.contains(answerValue)) {
            throw AuthException.validation("answer.value", "Must be YES, NO or NOT GIVEN.");
        }
    }

    /** Optional T30 content metadata; each field is type-checked only when present. */
    private static void validateSharedContentFields(Map<String, Object> content) {
        Object rawNumber = content.get("number");
        if (rawNumber != null && (!(rawNumber instanceof Integer number) || number < 1)) {
            throw AuthException.validation("content.number", "Must be an integer >= 1.");
        }
        requireOptionalText(content.get("groupKey"), "content.groupKey");
        requireOptionalText(content.get("groupTitle"), "content.groupTitle");
        requireOptionalText(content.get("groupInstructions"), "content.groupInstructions");
        requireOptionalText(content.get("imageUrl"), "content.imageUrl");
        Object rawSharedText = content.get("sharedText");
        if (rawSharedText != null && !(rawSharedText instanceof String)) {
            throw AuthException.validation("content.sharedText", "Must be a string.");
        }
        Object rawPool = content.get("pool");
        if (rawPool != null) {
            if (!(rawPool instanceof List<?> list) || list.size() > MAX_POOL_ENTRIES) {
                throw AuthException.validation("content.pool",
                        "Must be an array of at most 40 non-empty strings.");
            }
            for (Object item : list) {
                if (!(item instanceof String text) || text.isBlank()) {
                    throw AuthException.validation("content.pool",
                        "Must be an array of at most 40 non-empty strings.");
                }
            }
        }
        Object rawBlankCount = content.get("blankCount");
        if (rawBlankCount != null && (!(rawBlankCount instanceof Integer blankCount)
                || blankCount < MIN_BLANK_COUNT || blankCount > MAX_BLANK_COUNT)) {
            throw AuthException.validation("content.blankCount",
                    "Must be an integer between 1 and 20.");
        }
    }

    private static void requireOptionalText(Object value, String field) {
        if (value != null && (!(value instanceof String text) || text.isBlank())) {
            throw AuthException.validation(field, "Must be a non-empty string.");
        }
    }

    private static List<String> requireMatchingPool(Map<String, Object> content) {
        Object rawPool = content.get("pool");
        if (!(rawPool instanceof List<?> list) || list.isEmpty()) {
            throw AuthException.validation("content.pool",
                    "Must be a non-empty array of non-empty strings.");
        }
        List<String> pool = new ArrayList<>(list.size());
        for (Object item : list) {
            if (!(item instanceof String text) || text.isBlank()) {
                throw AuthException.validation("content.pool",
                        "Must be a non-empty array of non-empty strings.");
            }
            pool.add(text);
        }
        return pool;
    }

    /**
     * Validates that {@code prompt} has exactly {@code {{1}}}..{@code {{n}}} placeholders where
     * {@code n = blankCount} (default 1) and returns {@code n}.
     */
    private static int validateCompletionPlaceholders(String prompt, Map<String, Object> content) {
        Object rawBlankCount = content.get("blankCount");
        int blankCount = rawBlankCount == null ? 1 : (Integer) rawBlankCount;
        Matcher matcher = COMPLETION_PLACEHOLDER.matcher(prompt);
        Set<Integer> seen = new HashSet<>();
        int matchCount = 0;
        while (matcher.find()) {
            matchCount++;
            int index;
            try {
                index = Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException ex) {
                throw AuthException.validation("content.prompt",
                        "Placeholders must be {{1}}..{{" + blankCount + "}}.");
            }
            if (index < 1 || index > blankCount || !seen.add(index)) {
                throw AuthException.validation("content.prompt",
                        "Placeholders must be {{1}}..{{" + blankCount + "}}.");
            }
        }
        if (matchCount == 0) {
            // T58 表单允许用连续下划线（如 "Name: ____"）表示填空；按组计数即可。
            Matcher underscores = Pattern.compile("_{2,}").matcher(prompt);
            int groups = 0;
            while (underscores.find()) {
                groups++;
            }
            if (groups == blankCount) {
                return blankCount;
            }
        }
        if (matchCount != blankCount || seen.size() != blankCount) {
            throw AuthException.validation("content.prompt",
                    "Placeholders must be {{1}}..{{" + blankCount + "}} and match blankCount.");
        }
        return blankCount;
    }

    private static void rejectAnswerValue(Map<String, Object> answer) {
        if (answer.get("value") != null) {
            throw AuthException.validation("answer.value",
                    "Must be omitted when values is used.");
        }
    }

    private static List<String> requireAnswerValues(
            Map<String, Object> answer,
            int minSize,
            int maxSize,
            String message
    ) {
        Object raw = answer.get("values");
        if (!(raw instanceof List<?> list) || list.size() < minSize || list.size() > maxSize) {
            throw AuthException.validation("answer.values", message);
        }
        List<String> values = new ArrayList<>(list.size());
        for (Object item : list) {
            if (!(item instanceof String text) || text.isBlank()) {
                throw AuthException.validation("answer.values", message);
            }
            values.add(text);
        }
        return values;
    }

    private static boolean isKnownOption(String value, List<String> options) {
        if (options == null) {
            return false;
        }
        return options.contains(value) || isOptionLabel(value, options.size());
    }

    /** ESSAY: prompt + optional minWords 50-1000; no options and no graded answer. */
    private static void validateEssayContent(Map<String, Object> content) {
        Object rawOptions = content.get("options");
        if (rawOptions != null && (!(rawOptions instanceof List<?> list) || !list.isEmpty())) {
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
        Object rawOptions = content.get("options");
        if (rawOptions != null && (!(rawOptions instanceof List<?> list) || !list.isEmpty())) {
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
            if (type == QuestionType.MULTIPLE_ANSWER) {
                throw AuthException.validation("content.options",
                        "Must be an array of at least 3 non-empty strings.");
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
        if (type == QuestionType.MULTIPLE_ANSWER && list.size() < MIN_MULTIPLE_ANSWER_OPTIONS) {
            throw AuthException.validation("content.options",
                    "Must contain at least 3 non-empty strings.");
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
