package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.practice.domain.MatchingPool;
import com.ielts.platform.business.practice.domain.QuestionAnswer;
import com.ielts.platform.business.practice.domain.QuestionContent;
import com.ielts.platform.business.practice.domain.QuestionExplanation;
import com.ielts.platform.business.practice.domain.QuestionType;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Type-aware shape rules for the T58 administrator question object. It sits on top of the
 * legacy {@link QuestionPayloadValidator}: the legacy validator still guards shared JSON
 * structures and the T30/T28 payload rules, while this class enforces the T58 per-type rules and
 * normalizes shorthand verdicts before persistence.
 *
 * <p>All messages are Chinese because the T59 form displays them directly.
 */
public final class QuestionShapeValidator {

    private static final int MIN_SINGLE_CHOICE_OPTIONS = 2;
    private static final int MIN_MULTIPLE_ANSWER_OPTIONS = 3;
    private static final int MIN_MATCHING_POOL = 2;
    private static final int MIN_BLANK_COUNT = 1;
    private static final int MAX_BLANK_COUNT = 10;
    private static final int MAX_SHORT_ANSWER_WORDS = 5;
    private static final int MIN_ESSAY_WORDS = 50;
    private static final int MAX_ESSAY_WORDS = 1000;
    private static final int MAX_BULLET_POINTS = 5;
    private static final Set<String> SPEAKING_PARTS = Set.of("PART1", "PART2", "PART3");

    private final ObjectMapper objectMapper;
    private final QuestionPayloadValidator payloadValidator;

    public QuestionShapeValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.payloadValidator = new QuestionPayloadValidator(objectMapper);
    }

    /**
     * Validates one question, normalizes shorthand answers and returns canonical JSON documents
     * ready for persistence.
     */
    public ValidatedQuestion validate(
            QuestionType type,
            QuestionContent content,
            QuestionAnswer answer,
            QuestionExplanation explanation
    ) {
        List<Violation> violations = violations(type, content, answer, explanation);
        if (!violations.isEmpty()) {
            Violation first = violations.get(0);
            throw AuthException.validation(first.field(), first.message());
        }
        QuestionContent safeContent = content == null ? emptyContent() : content;
        QuestionAnswer safeAnswer = answer == null ? new QuestionAnswer(null, List.of()) : answer;
        QuestionExplanation safeExplanation = explanation;
        QuestionAnswer normalizedAnswer = normalizeAnswer(type, safeAnswer);

        String contentJson = write(safeContent, "content");
        String answerJson = write(normalizedAnswer, "answer");
        String explanationJson = safeExplanation == null ? null : write(safeExplanation, "explanation");
        try {
            payloadValidator.validate(type, contentJson, answerJson, explanationJson);
        } catch (AuthException ex) {
            throw translatePayloadFailure(ex);
        }
        return new ValidatedQuestion(
                type, safeContent, normalizedAnswer, safeExplanation,
                contentJson, answerJson, explanationJson);
    }

    /**
     * Collects every shape violation for the import preview. Each entry is formatted as
     * {@code parts[i].questions[j].answer: 中文说明}.
     */
    public List<String> collectErrors(
            QuestionType type,
            QuestionContent content,
            QuestionAnswer answer,
            QuestionExplanation explanation,
            String pathPrefix
    ) {
        List<Violation> violations = violations(type, content, answer, explanation);
        List<String> errors = new ArrayList<>();
        if (!violations.isEmpty()) {
            for (Violation violation : violations) {
                errors.add(formatPath(pathPrefix, violation.field()) + ": " + violation.message());
            }
            return errors;
        }
        try {
            validate(type, content, answer, explanation);
        } catch (AuthException ex) {
            if (ex.details().isEmpty()) {
                errors.add(pathPrefix + ": " + ex.getMessage());
            } else {
                var detail = ex.details().get(0);
                errors.add(formatPath(pathPrefix, detail.field()) + ": " + detail.reason());
            }
        }
        return errors;
    }

    private List<Violation> violations(
            QuestionType type,
            QuestionContent content,
            QuestionAnswer answer,
            QuestionExplanation explanation
    ) {
        List<Violation> violations = new ArrayList<>();
        QuestionContent safeContent = content == null ? emptyContent() : content;
        QuestionAnswer safeAnswer = answer == null ? new QuestionAnswer(null, List.of()) : answer;

        if (content == null || isBlank(safeContent.prompt())) {
            violations.add(new Violation("content.prompt", "题干不能为空"));
        }
        if (explanation != null && isBlank(explanation.text())) {
            violations.add(new Violation("explanation.text", "解析内容不能为空"));
        }

        switch (type) {
            case SINGLE_CHOICE -> validateSingleChoice(safeContent, safeAnswer, violations);
            case MULTIPLE_ANSWER -> validateMultipleAnswer(safeContent, safeAnswer, violations);
            case TRUE_FALSE_NOT_GIVEN -> validateTrueFalse(safeAnswer, violations);
            case YES_NO_NOT_GIVEN -> validateYesNo(safeAnswer, violations);
            case MATCHING -> validateMatching(safeContent, safeAnswer, violations);
            case COMPLETION -> validateCompletion(safeContent, safeAnswer, violations);
            case SHORT_ANSWER -> validateShortAnswer(safeAnswer, violations);
            case ESSAY -> validateEssay(safeContent, safeAnswer, violations);
            case SPEAKING_PROMPT -> validateSpeaking(safeContent, safeAnswer, violations);
        }
        return violations;
    }

    private static void validateSingleChoice(
            QuestionContent content,
            QuestionAnswer answer,
            List<Violation> violations
    ) {
        List<String> options = safeList(content.options());
        if (options.size() < MIN_SINGLE_CHOICE_OPTIONS) {
            violations.add(new Violation("content.options", "单选题至少需要 2 个选项"));
            return;
        }
        String value = trimToNull(answer.value());
        if (value == null) {
            violations.add(new Violation("answer.value", "单选题答案不能为空"));
        } else if (!isValidOptionLabel(value, options.size())) {
            violations.add(new Violation("answer.value", "单选题答案必须是选项键（A/B/C…）"));
        }
    }

    private static void validateMultipleAnswer(
            QuestionContent content,
            QuestionAnswer answer,
            List<Violation> violations
    ) {
        List<String> options = safeList(content.options());
        if (options.size() < MIN_MULTIPLE_ANSWER_OPTIONS) {
            violations.add(new Violation("content.options", "多选题至少需要 3 个选项"));
            return;
        }
        List<String> values = answer.values();
        if (values == null || values.isEmpty()) {
            violations.add(new Violation("answer.values", "多选题答案至少需要选择 1 个选项"));
            return;
        }
        Set<String> seen = new HashSet<>();
        boolean invalid = false;
        boolean duplicate = false;
        for (String raw : values) {
            String value = trimToNull(raw);
            if (value == null || !isValidOptionLabel(value, options.size())) {
                invalid = true;
                continue;
            }
            String normalized = value.toUpperCase(Locale.ROOT);
            if (!seen.add(normalized)) {
                duplicate = true;
            }
        }
        if (invalid) {
            violations.add(new Violation("answer.values", "多选题答案只能填写选项键（A/B/C…）"));
        }
        if (duplicate) {
            violations.add(new Violation("answer.values", "多选题答案不能重复"));
        }
    }

    private static void validateTrueFalse(QuestionAnswer answer, List<Violation> violations) {
        if (normalizeTrueFalse(answer.value()) == null) {
            violations.add(new Violation("answer.value", "判断题答案必须是 TRUE、FALSE 或 NOT GIVEN"));
        }
    }

    private static void validateYesNo(QuestionAnswer answer, List<Violation> violations) {
        if (normalizeYesNo(answer.value()) == null) {
            violations.add(new Violation("answer.value", "是非题答案必须是 YES、NO 或 NOT GIVEN"));
        }
    }

    private static void validateMatching(
            QuestionContent content,
            QuestionAnswer answer,
            List<Violation> violations
    ) {
        List<String> pool = safeList(content.pool());
        if (pool.size() < MIN_MATCHING_POOL) {
            violations.add(new Violation("content.pool", "匹配题选项池至少需要 2 项"));
            return;
        }
        String value = trimToNull(answer.value());
        if (value == null || !MatchingPool.containsKey(pool, value)) {
            violations.add(new Violation("answer.value", "匹配题答案必须是选项池中的键"));
        }
    }

    private static void validateCompletion(
            QuestionContent content,
            QuestionAnswer answer,
            List<Violation> violations
    ) {
        int blankCount = content.blankCount() == null ? 1 : content.blankCount();
        if (blankCount < MIN_BLANK_COUNT || blankCount > MAX_BLANK_COUNT) {
            violations.add(new Violation("content.blankCount", "填空题空格数必须在 1 到 10 之间"));
        }
        List<String> values = answer.values();
        if (values == null || values.size() != blankCount) {
            violations.add(new Violation("answer.values", "填空题答案数量必须等于空格数"));
            return;
        }
        for (String value : values) {
            if (isBlank(value)) {
                violations.add(new Violation("answer.values", "填空题每个空都必须填写答案"));
                return;
            }
        }
    }

    private static void validateShortAnswer(QuestionAnswer answer, List<Violation> violations) {
        String value = trimToNull(answer.value());
        if (value == null) {
            violations.add(new Violation("answer.value", "简答题答案不能为空"));
            return;
        }
        if (wordCount(value) > MAX_SHORT_ANSWER_WORDS) {
            violations.add(new Violation("answer.value", "简答题答案不能超过 5 个词"));
        }
    }

    private static void validateEssay(
            QuestionContent content,
            QuestionAnswer answer,
            List<Violation> violations
    ) {
        if (content.options() != null && !content.options().isEmpty()) {
            violations.add(new Violation("content.options", "作文题不能设置选项"));
        }
        if (content.minWords() != null
                && (content.minWords() < MIN_ESSAY_WORDS || content.minWords() > MAX_ESSAY_WORDS)) {
            violations.add(new Violation("content.minWords", "作文字数必须在 50 到 1000 之间"));
        }
        if (!answer.isEmpty()) {
            violations.add(new Violation("answer.value", "作文题不需要填写答案"));
        }
    }

    private static void validateSpeaking(
            QuestionContent content,
            QuestionAnswer answer,
            List<Violation> violations
    ) {
        if (content.options() != null && !content.options().isEmpty()) {
            violations.add(new Violation("content.options", "口语题不能设置选项"));
        }
        if (!isBlank(content.part()) && !SPEAKING_PARTS.contains(content.part())) {
            violations.add(new Violation("content.part", "口语部分只能是 PART1、PART2 或 PART3"));
        }
        List<String> bulletPoints = content.bulletPoints();
        if (bulletPoints != null && bulletPoints.size() > MAX_BULLET_POINTS) {
            violations.add(new Violation("content.bulletPoints", "口语要点最多 5 条且不能为空"));
        }
        if (bulletPoints != null) {
            for (String point : bulletPoints) {
                if (isBlank(point)) {
                    violations.add(new Violation("content.bulletPoints", "口语要点最多 5 条且不能为空"));
                    break;
                }
            }
        }
        if (!answer.isEmpty()) {
            violations.add(new Violation("answer.value", "口语题不需要填写答案"));
        }
    }

    private static QuestionAnswer normalizeAnswer(QuestionType type, QuestionAnswer answer) {
        return switch (type) {
            case SINGLE_CHOICE -> {
                String value = trimToNull(answer.value());
                if (value != null) {
                    value = value.toUpperCase(Locale.ROOT);
                }
                yield new QuestionAnswer(value, List.of());
            }
            case MULTIPLE_ANSWER -> {
                List<String> values = answer.values() == null ? List.of() : answer.values();
                List<String> normalized = values.stream()
                        .map(value -> value == null ? null : value.strip().toUpperCase(Locale.ROOT))
                        .toList();
                yield new QuestionAnswer(null, normalized);
            }
            case TRUE_FALSE_NOT_GIVEN ->
                    new QuestionAnswer(normalizeTrueFalse(answer.value()), List.of());
            case YES_NO_NOT_GIVEN ->
                    new QuestionAnswer(normalizeYesNo(answer.value()), List.of());
            case MATCHING -> new QuestionAnswer(
                    answer.value() == null ? null : answer.value().strip(), List.of());
            case SHORT_ANSWER -> new QuestionAnswer(
                    answer.value() == null ? null : answer.value().strip(), List.of());
            case COMPLETION -> new QuestionAnswer(null, answer.values() == null
                    ? List.of()
                    : answer.values().stream()
                            .map(value -> value == null ? null : value.strip())
                            .toList());
            case ESSAY, SPEAKING_PROMPT -> new QuestionAnswer(null, List.of());
        };
    }

    private static String normalizeTrueFalse(String raw) {
        String token = normalizeVerdictToken(raw);
        if (token == null) {
            return null;
        }
        return switch (token) {
            case "T", "TRUE" -> "TRUE";
            case "F", "FALSE" -> "FALSE";
            case "NG", "NOT GIVEN", "NOTGIVEN", "NOT_GIVEN" -> "NOT GIVEN";
            default -> null;
        };
    }

    private static String normalizeYesNo(String raw) {
        String token = normalizeVerdictToken(raw);
        if (token == null) {
            return null;
        }
        return switch (token) {
            case "Y", "YES" -> "YES";
            case "N", "NO" -> "NO";
            case "NG", "NOT GIVEN", "NOTGIVEN", "NOT_GIVEN" -> "NOT GIVEN";
            default -> null;
        };
    }

    private static String normalizeVerdictToken(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        return value.toUpperCase(Locale.ROOT).replace('_', ' ').replaceAll("\\s+", " ");
    }

    private static boolean isValidOptionLabel(String raw, int optionCount) {
        String value = raw.strip();
        if (value.length() != 1) {
            return false;
        }
        char letter = Character.toUpperCase(value.charAt(0));
        return letter >= 'A' && letter - 'A' < optionCount;
    }

    private static int wordCount(String value) {
        String stripped = value.strip();
        if (stripped.isEmpty()) {
            return 0;
        }
        return stripped.split("\\s+").length;
    }

    private static List<String> safeList(List<String> list) {
        return list == null ? List.of() : list;
    }

    private static QuestionContent emptyContent() {
        return new QuestionContent(
                null, List.of(), null, null, List.of(),
                null, null, null, null, null, null, null, null);
    }

    private static String formatPath(String pathPrefix, String field) {
        String suffix = field == null ? "" : field;
        if (suffix.startsWith("answer.")) {
            suffix = "answer";
        }
        if (suffix.isEmpty()) {
            return pathPrefix;
        }
        return pathPrefix == null || pathPrefix.isEmpty() ? suffix : pathPrefix + "." + suffix;
    }

    private AuthException translatePayloadFailure(AuthException ex) {
        if (ex.details().isEmpty()) {
            return AuthException.validation("content", "题目内容格式不正确");
        }
        var detail = ex.details().get(0);
        String field = detail.field() == null ? "content" : detail.field();
        String message = switch (field) {
            case "content.prompt" -> "题干填写不完整，填空题占位符必须与空格数一致";
            case "content.options" -> "选项设置不正确";
            case "content.blankCount" -> "填空题空格数必须在 1 到 10 之间";
            case "content.pool" -> "匹配题选项池设置不正确";
            case "content.minWords" -> "作文字数必须在 50 到 1000 之间";
            case "content.part" -> "口语部分只能是 PART1、PART2 或 PART3";
            case "content.bulletPoints" -> "口语要点最多 5 条且不能为空";
            case "answer.value", "answer.values" -> "答案填写不正确";
            case "explanation.text" -> "解析内容不能为空";
            default -> "题目内容格式不正确";
        };
        return AuthException.validation(field, message);
    }

    private String write(Object value, String field) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException ex) {
            throw AuthException.validation(field, "题目内容格式不正确");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public record Violation(String field, String message) {
    }

    public record ValidatedQuestion(
            QuestionType type,
            QuestionContent content,
            QuestionAnswer answer,
            QuestionExplanation explanation,
            String contentJson,
            String answerJson,
            String explanationJson
    ) {
    }
}
