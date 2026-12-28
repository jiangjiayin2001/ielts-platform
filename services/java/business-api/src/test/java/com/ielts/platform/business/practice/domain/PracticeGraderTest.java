package com.ielts.platform.business.practice.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Deterministic auto-grading rules of all nine IELTS question types (T30). Covers both the correct
 * branch and common mistakes per type, the non-crossing verdict vocabularies and the {@code /}
 * alternatives of short answers.
 */
class PracticeGraderTest {

    @Test
    @DisplayName("SINGLE_CHOICE accepts the option label or the exact option text and rejects another option")
    void gradesSingleChoice() {
        QuestionContent content = content(List.of("reduce traffic", "raise taxes"), List.of(), null);

        assertThat(PracticeGrader.isCorrect(QuestionType.SINGLE_CHOICE, content,
                answer("A"), answer("reduce traffic"))).isTrue();
        assertThat(PracticeGrader.isCorrect(QuestionType.SINGLE_CHOICE, content,
                answer("A"), answer("a"))).isTrue();
        assertThat(PracticeGrader.isCorrect(QuestionType.SINGLE_CHOICE, content,
                answer("A"), answer("B"))).isFalse();
    }

    @Test
    @DisplayName("MULTIPLE_ANSWER requires the exact set: order ignored, extra or missing options wrong")
    void gradesMultipleAnswer() {
        QuestionContent content = content(List.of("A", "B", "C", "D"), List.of(), null);

        assertThat(PracticeGrader.isCorrect(QuestionType.MULTIPLE_ANSWER, content,
                values("A", "C"), values("C", "a"))).isTrue();
        assertThat(PracticeGrader.isCorrect(QuestionType.MULTIPLE_ANSWER, content,
                values("A", "C"), values("A"))).isFalse();
        assertThat(PracticeGrader.isCorrect(QuestionType.MULTIPLE_ANSWER, content,
                values("A", "C"), values("A", "B", "C"))).isFalse();
        assertThat(PracticeGrader.isCorrect(QuestionType.MULTIPLE_ANSWER, content,
                values("A", "C"), values("A", "D"))).isFalse();
    }

    @Test
    @DisplayName("TRUE_FALSE_NOT_GIVEN accepts T/F/NG aliases but never YES/NO")
    void gradesTrueFalseNotGiven() {
        QuestionContent content = content(List.of(), List.of(), null);

        assertThat(PracticeGrader.isCorrect(QuestionType.TRUE_FALSE_NOT_GIVEN, content,
                answer("FALSE"), answer("F"))).isTrue();
        assertThat(PracticeGrader.isCorrect(QuestionType.TRUE_FALSE_NOT_GIVEN, content,
                answer("NOT GIVEN"), answer("NG"))).isTrue();
        assertThat(PracticeGrader.isCorrect(QuestionType.TRUE_FALSE_NOT_GIVEN, content,
                answer("TRUE"), answer("FALSE"))).isFalse();
        assertThat(PracticeGrader.isCorrect(QuestionType.TRUE_FALSE_NOT_GIVEN, content,
                answer("TRUE"), answer("YES"))).isFalse();
    }

    @Test
    @DisplayName("YES_NO_NOT_GIVEN accepts Y/N/NG aliases and rejects TRUE/FALSE")
    void gradesYesNoNotGiven() {
        QuestionContent content = content(List.of(), List.of(), null);

        assertThat(PracticeGrader.isCorrect(QuestionType.YES_NO_NOT_GIVEN, content,
                answer("YES"), answer("y"))).isTrue();
        assertThat(PracticeGrader.isCorrect(QuestionType.YES_NO_NOT_GIVEN, content,
                answer("NOT GIVEN"), answer("NG"))).isTrue();
        assertThat(PracticeGrader.isCorrect(QuestionType.YES_NO_NOT_GIVEN, content,
                answer("YES"), answer("TRUE"))).isFalse();
        assertThat(PracticeGrader.isCorrect(QuestionType.YES_NO_NOT_GIVEN, content,
                answer("NO"), answer("D"))).isFalse();
    }

    @Test
    @DisplayName("MATCHING compares pool keys case-insensitively and accepts the full pool entry")
    void gradesMatching() {
        List<String> pool = List.of("i. quiet study", "ii. outdoor seating", "iii. long opening hours");
        QuestionContent content = content(List.of(), pool, null);

        assertThat(PracticeGrader.isCorrect(QuestionType.MATCHING, content,
                answer("iii"), answer("III"))).isTrue();
        assertThat(PracticeGrader.isCorrect(QuestionType.MATCHING, content,
                answer("ii"), answer("ii. outdoor seating"))).isTrue();
        assertThat(PracticeGrader.isCorrect(QuestionType.MATCHING, content,
                answer("ii"), answer("i"))).isFalse();
    }

    @Test
    @DisplayName("COMPLETION compares blank by blank and requires the full values length")
    void gradesCompletion() {
        QuestionContent content = content(List.of(), List.of(), 2);

        assertThat(PracticeGrader.isCorrect(QuestionType.COMPLETION, content,
                values("library", "9 am"), values("Library.", "9 AM"))).isTrue();
        assertThat(PracticeGrader.isCorrect(QuestionType.COMPLETION, content,
                values("library", "9 am"), values("library", "10 am"))).isFalse();
        assertThat(PracticeGrader.isCorrect(QuestionType.COMPLETION, content,
                values("library", "9 am"), values("library"))).isFalse();
    }

    @Test
    @DisplayName("SHORT_ANSWER normalizes punctuation/case/whitespace and honours slash alternatives")
    void gradesShortAnswer() {
        QuestionContent content = content(List.of(), List.of(), null);

        assertThat(PracticeGrader.isCorrect(QuestionType.SHORT_ANSWER, content,
                answer("cargo bike/bicycle"), answer("  Bicycle.  "))).isTrue();
        assertThat(PracticeGrader.isCorrect(QuestionType.SHORT_ANSWER, content,
                answer("cargo bike/bicycle"), answer("cargo   bike,"))).isTrue();
        assertThat(PracticeGrader.isCorrect(QuestionType.SHORT_ANSWER, content,
                answer("cargo bike/bicycle"), answer("car"))).isFalse();
    }

    @Test
    @DisplayName("ESSAY and SPEAKING_PROMPT are not gradable and never count as correct")
    void essayAndSpeakingAreNotGraded() {
        QuestionContent content = content(List.of(), List.of(), null);

        assertThat(QuestionType.ESSAY.gradable()).isFalse();
        assertThat(QuestionType.SPEAKING_PROMPT.gradable()).isFalse();
        assertThat(PracticeGrader.isCorrect(QuestionType.ESSAY, content,
                new QuestionAnswer(null, List.of()), answer("anything"))).isFalse();
        assertThat(PracticeGrader.isCorrect(QuestionType.SPEAKING_PROMPT, content,
                new QuestionAnswer(null, List.of()), answer("anything"))).isFalse();
        assertThat(QuestionType.values()).hasSize(9);
        assertThat(List.of(
                QuestionType.SINGLE_CHOICE, QuestionType.MULTIPLE_ANSWER,
                QuestionType.TRUE_FALSE_NOT_GIVEN, QuestionType.YES_NO_NOT_GIVEN,
                QuestionType.MATCHING, QuestionType.COMPLETION, QuestionType.SHORT_ANSWER))
                .allSatisfy(type -> assertThat(type.gradable()).isTrue());
    }

    @Test
    @DisplayName("normalization trims, collapses whitespace, drops trailing dots/commas and lower-cases")
    void normalizesText() {
        assertThat(PracticeGrader.normalize("  Not   Given. ")).isEqualTo("not given");
        assertThat(PracticeGrader.normalize(" 42 Park Road,\n ")).isEqualTo("42 park road");
        assertThat(PracticeGrader.normalize(null)).isEmpty();
    }

    private static QuestionContent content(List<String> options, List<String> pool, Integer blankCount) {
        return new QuestionContent(
                "Question", options, null, null, List.of(),
                null, null, null, null, null, null, pool, blankCount);
    }

    private static QuestionAnswer answer(String value) {
        return new QuestionAnswer(value, List.of());
    }

    private static QuestionAnswer values(String... values) {
        return new QuestionAnswer(null, List.of(values));
    }
}
