package com.ielts.platform.business.practice.domain;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Single place where deterministic auto-grading of the nine IELTS question types lives.
 *
 * <p>Normalization: trim outer whitespace, collapse inner whitespace, drop trailing full stops /
 * commas, lower-case (digits are kept as-is). Type rules:
 * <ul>
 *   <li>{@code SINGLE_CHOICE}: option key equality, accepting either the label ({@code A/B/C...})
 *       or the exact option text on both sides;</li>
 *   <li>{@code MULTIPLE_ANSWER}: the selected sets must be exactly equal (order ignored; omitting,
 *       adding or picking a wrong option is wrong);</li>
 *   <li>{@code TRUE_FALSE_NOT_GIVEN} / {@code YES_NO_NOT_GIVEN}: verdict tokens are normalized
 *       ({@code T/F/NG}, {@code TRUE/FALSE/NOT GIVEN}, {@code Y/N/NG}, {@code YES/NO/NOT GIVEN}) but
 *       the two vocabularies never cross-match ({@code TRUE} is not {@code YES});</li>
 *   <li>{@code MATCHING}: matching keys are equal ({@code iii}, {@code A});</li>
 *   <li>{@code COMPLETION}: {@code values} length must equal the number of blanks and every blank
 *       must match;</li>
 *   <li>{@code SHORT_ANSWER}: normalized answer equality, with {@code /} alternatives such as
 *       {@code cargo bike/bicycle} matching any one alternative;</li>
 *   <li>{@code ESSAY} / {@code SPEAKING_PROMPT}: never gradable, always {@code false} here.</li>
 * </ul>
 */
public final class PracticeGrader {

    private static final Set<String> TFNG_TOKENS = Set.of("TRUE", "FALSE", "NOT GIVEN");
    private static final Set<String> YNNG_TOKENS = Set.of("YES", "NO", "NOT GIVEN");

    private PracticeGrader() {
    }

    /**
     * Whether {@code given} counts as correct for {@code expected} under the question's type.
     * Non-gradable types always return {@code false}; callers store {@code is_correct = NULL} for
     * them instead of calling this method.
     */
    public static boolean isCorrect(
            QuestionType type,
            QuestionContent content,
            QuestionAnswer expected,
            QuestionAnswer given
    ) {
        if (type == null || !type.gradable() || expected == null || given == null) {
            return false;
        }
        List<String> options = content == null ? List.of() : content.options();
        List<String> pool = content == null ? List.of() : content.pool();
        return switch (type) {
            case SINGLE_CHOICE -> gradeSingleChoice(options, expected, given);
            case MULTIPLE_ANSWER -> gradeMultipleAnswer(options, expected, given);
            case TRUE_FALSE_NOT_GIVEN -> gradeVerdict(options, expected, given, TFNG_TOKENS, false);
            case YES_NO_NOT_GIVEN -> gradeVerdict(options, expected, given, YNNG_TOKENS, true);
            case MATCHING -> gradeMatching(pool, expected, given);
            case COMPLETION -> gradeCompletion(content, expected, given);
            case SHORT_ANSWER -> gradeShortAnswer(expected, given);
            case ESSAY, SPEAKING_PROMPT -> false;
        };
    }

    private static boolean gradeSingleChoice(
            List<String> options,
            QuestionAnswer expected,
            QuestionAnswer given
    ) {
        String expectedValue = primaryValue(expected);
        String givenValue = primaryValue(given);
        if (expectedValue == null || givenValue == null) {
            return false;
        }
        return canonicalOptionToken(expectedValue, options).equals(canonicalOptionToken(givenValue, options));
    }

    private static boolean gradeMultipleAnswer(
            List<String> options,
            QuestionAnswer expected,
            QuestionAnswer given
    ) {
        List<String> expectedValues = multipleValues(expected);
        List<String> givenValues = multipleValues(given);
        if (expectedValues.isEmpty() || givenValues.isEmpty()) {
            return false;
        }
        Set<String> expectedSet = new LinkedHashSet<>();
        for (String value : expectedValues) {
            expectedSet.add(canonicalOptionToken(value, options));
        }
        Set<String> givenSet = new LinkedHashSet<>();
        for (String value : givenValues) {
            givenSet.add(canonicalOptionToken(value, options));
        }
        return expectedSet.equals(givenSet);
    }

    private static boolean gradeVerdict(
            List<String> options,
            QuestionAnswer expected,
            QuestionAnswer given,
            Set<String> vocabulary,
            boolean yesNo
    ) {
        String expectedValue = primaryValue(expected);
        String givenValue = primaryValue(given);
        if (expectedValue == null || givenValue == null) {
            return false;
        }
        String expectedToken = verdictToken(expectedValue, options, vocabulary, yesNo);
        String givenToken = verdictToken(givenValue, options, vocabulary, yesNo);
        return expectedToken != null && expectedToken.equals(givenToken);
    }

    private static boolean gradeMatching(List<String> pool, QuestionAnswer expected, QuestionAnswer given) {
        String expectedValue = primaryValue(expected);
        String givenValue = primaryValue(given);
        if (expectedValue == null || givenValue == null) {
            return false;
        }
        return MatchingPool.resolveKey(pool, normalize(expectedValue))
                .equals(MatchingPool.resolveKey(pool, normalize(givenValue)));
    }

    private static boolean gradeCompletion(QuestionContent content, QuestionAnswer expected, QuestionAnswer given) {
        int blankCount = content == null || content.blankCount() == null ? 1 : content.blankCount();
        if (blankCount < 1) {
            return false;
        }
        List<String> expectedBlanks = completionBlanks(expected, blankCount);
        if (expectedBlanks.size() != blankCount) {
            return false;
        }
        List<String> givenBlanks = completionBlanks(given, blankCount);
        if (givenBlanks.size() != blankCount) {
            return false;
        }
        for (int i = 0; i < blankCount; i++) {
            if (!shortAnswerMatches(expectedBlanks.get(i), givenBlanks.get(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean gradeShortAnswer(QuestionAnswer expected, QuestionAnswer given) {
        String expectedValue = primaryValue(expected);
        String givenValue = primaryValue(given);
        if (expectedValue == null || givenValue == null) {
            return false;
        }
        return shortAnswerMatches(expectedValue, givenValue);
    }

    /** {@code expected} may carry {@code /} alternatives; whitespace around each alternative is ignored. */
    private static boolean shortAnswerMatches(String expected, String given) {
        String normalizedGiven = normalize(given);
        if (normalizedGiven.isEmpty()) {
            return false;
        }
        for (String alternative : expected.split("/")) {
            if (normalize(alternative).equals(normalizedGiven)) {
                return true;
            }
        }
        return false;
    }

    private static List<String> completionBlanks(QuestionAnswer answer, int blankCount) {
        if (answer.values() != null && !answer.values().isEmpty()) {
            return answer.values().stream().map(value -> value == null ? "" : value.strip()).toList();
        }
        if (answer.value() == null || answer.value().isBlank()) {
            return List.of();
        }
        if (blankCount == 1) {
            return List.of(answer.value().strip());
        }
        // Legacy single-string submission for a multi-blank completion: comma separated blanks.
        String[] parts = answer.value().split(",", -1);
        List<String> blanks = new ArrayList<>(parts.length);
        for (String part : parts) {
            blanks.add(part.strip());
        }
        return blanks;
    }

    private static List<String> multipleValues(QuestionAnswer answer) {
        if (answer.values() != null && !answer.values().isEmpty()) {
            return answer.values();
        }
        if (answer.value() == null || answer.value().isBlank()) {
            return List.of();
        }
        // Legacy single-string submission for a multiple-answer question: comma separated labels.
        List<String> values = new ArrayList<>();
        for (String part : answer.value().split(",", -1)) {
            if (!part.isBlank()) {
                values.add(part.strip());
            }
        }
        return values;
    }

    private static String primaryValue(QuestionAnswer answer) {
        if (answer.value() != null && !answer.value().isBlank()) {
            return answer.value();
        }
        if (answer.values() != null) {
            for (String value : answer.values()) {
                if (value != null && !value.isBlank()) {
                    return value;
                }
            }
        }
        return null;
    }

    /**
     * Maps an answer to a stable option token: {@code "@0"} for label A / the first option text,
     * otherwise the normalized text itself. This keeps label-based and text-based answers
     * comparable without accepting a different option.
     */
    private static String canonicalOptionToken(String value, List<String> options) {
        String collapsed = normalize(value);
        if (options != null && !options.isEmpty()) {
            String stripped = value == null ? "" : value.strip();
            if (stripped.length() == 1) {
                char letter = Character.toUpperCase(stripped.charAt(0));
                int index = letter - 'A';
                if (index >= 0 && index < options.size()) {
                    return "@" + index;
                }
            }
            for (int index = 0; index < options.size(); index++) {
                if (normalize(options.get(index)).equals(collapsed)) {
                    return "@" + index;
                }
            }
        }
        return collapsed;
    }

    private static String verdictToken(
            String value,
            List<String> options,
            Set<String> vocabulary,
            boolean yesNo
    ) {
        String candidate = resolveOptionText(value, options);
        String normalized = normalize(candidate);
        if (normalized.isEmpty()) {
            return null;
        }
        return switch (normalized) {
            case "true" -> vocabulary.contains("TRUE") ? "TRUE" : null;
            case "t" -> vocabulary.contains("TRUE") ? "TRUE" : null;
            case "false" -> vocabulary.contains("FALSE") ? "FALSE" : null;
            case "f" -> vocabulary.contains("FALSE") ? "FALSE" : null;
            case "yes" -> yesNo ? "YES" : null;
            case "y" -> yesNo ? "YES" : null;
            case "no" -> yesNo ? "NO" : null;
            case "n" -> yesNo ? "NO" : null;
            case "ng", "not given", "notgiven" -> "NOT GIVEN";
            default -> normalized;
        };
    }

    private static String resolveOptionText(String value, List<String> options) {
        if (options == null || options.isEmpty() || value == null) {
            return value;
        }
        String stripped = value.strip();
        if (stripped.length() == 1) {
            char letter = Character.toUpperCase(stripped.charAt(0));
            int index = letter - 'A';
            if (index >= 0 && index < options.size()) {
                return options.get(index);
            }
        }
        String normalized = normalize(stripped);
        for (String option : options) {
            if (normalize(option).equals(normalized)) {
                return option;
            }
        }
        return value;
    }

    /** Trim, collapse inner whitespace, drop trailing full stops/commas, lower-case. */
    static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String collapsed = raw.strip().replaceAll("\\s+", " ");
        while (collapsed.endsWith(".") || collapsed.endsWith(",")) {
            collapsed = collapsed.substring(0, collapsed.length() - 1).strip();
        }
        return collapsed.toLowerCase(Locale.ROOT);
    }
}
