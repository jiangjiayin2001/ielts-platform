package com.ielts.platform.business.practice.domain;

/**
 * Question presentation/grading type (V15 {@code questions.type} CHECK vocabulary).
 *
 * <p>Grading is textual for the seven auto-graded types: {@code SINGLE_CHOICE} compares the option
 * key, {@code MULTIPLE_ANSWER} compares the selected set, {@code TRUE_FALSE_NOT_GIVEN} /
 * {@code YES_NO_NOT_GIVEN} compare verdict tokens, {@code MATCHING} compares matching keys,
 * {@code COMPLETION} compares every blank and {@code SHORT_ANSWER} compares the normalized
 * free-text answer. {@code ESSAY} and {@code SPEAKING_PROMPT} are <strong>not graded
 * automatically</strong>: their answer row stores {@code is_correct = NULL} and the result marks
 * them as pending review ({@code gradable = false}). AI-assisted grading is out of scope.
 */
public enum QuestionType {
    SINGLE_CHOICE,
    MULTIPLE_ANSWER,
    TRUE_FALSE_NOT_GIVEN,
    YES_NO_NOT_GIVEN,
    MATCHING,
    COMPLETION,
    SHORT_ANSWER,
    ESSAY,
    SPEAKING_PROMPT;

    /** Whether an answer of this type can be compared textually at submit time. */
    public boolean gradable() {
        return this != ESSAY && this != SPEAKING_PROMPT;
    }
}
