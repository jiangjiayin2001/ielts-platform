package com.ielts.platform.business.practice.domain;

/**
 * Question presentation/grading type (V14 {@code questions.type} CHECK vocabulary).
 *
 * <p>Grading is textual for the three auto-graded types: {@code SINGLE_CHOICE} compares the option
 * key, {@code TRUE_FALSE_NOT_GIVEN} compares the verdict token, {@code SHORT_ANSWER} compares the
 * normalized free-text answer. {@code ESSAY} and {@code SPEAKING_PROMPT} are <strong>not graded
 * automatically</strong> in this milestone: their answer row stores {@code is_correct = NULL} and
 * the result marks them as pending review ({@code gradable = false}). AI-assisted grading is out
 * of scope.
 */
public enum QuestionType {
    SINGLE_CHOICE,
    TRUE_FALSE_NOT_GIVEN,
    SHORT_ANSWER,
    ESSAY,
    SPEAKING_PROMPT;

    /** Whether an answer of this type can be compared textually at submit time. */
    public boolean gradable() {
        return this == SINGLE_CHOICE || this == TRUE_FALSE_NOT_GIVEN || this == SHORT_ANSWER;
    }
}
