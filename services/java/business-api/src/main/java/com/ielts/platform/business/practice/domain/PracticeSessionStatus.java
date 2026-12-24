package com.ielts.platform.business.practice.domain;

/**
 * Lifecycle of a practice attempt (V12 {@code practice_sessions.status} CHECK vocabulary).
 *
 * <p>{@code status} is the concurrency guard for submit (ADR 0004): the transition
 * {@code IN_PROGRESS -> SUBMITTED} is a single conditional UPDATE, never select-then-write, so a
 * double submit can never overwrite an already graded attempt.
 */
public enum PracticeSessionStatus {
    IN_PROGRESS,
    SUBMITTED;

    public String toDatabase() {
        return name();
    }
}
