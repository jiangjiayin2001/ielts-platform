package com.ielts.platform.business.practice.domain;

/**
 * Question presentation/grading type (V12 {@code questions.type} CHECK vocabulary).
 *
 * <p>Grading is textual for all three types: {@code SINGLE_CHOICE} compares the option key,
 * {@code TRUE_FALSE_NOT_GIVEN} compares the verdict token, {@code SHORT_ANSWER} compares the
 * normalized free-text answer. AI-assisted grading is out of scope for M1-2.
 */
public enum QuestionType {
    SINGLE_CHOICE,
    TRUE_FALSE_NOT_GIVEN,
    SHORT_ANSWER
}
