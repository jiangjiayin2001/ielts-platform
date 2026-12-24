package com.ielts.platform.business.admin.practice.domain;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Accepted CEFR / IELTS level vocabulary for question sets.
 *
 * <p>There is deliberately no "unspecified" sentinel: {@code question_sets.level} is NOT NULL and
 * the admin API requires a real level so learners never see a placeholder value.
 */
public enum AdminQuestionSetLevel {
    A1, A2, B1, B2, C1, C2;

    private static final String ALLOWED_VALUES = Arrays.stream(values())
            .map(Enum::name)
            .collect(Collectors.joining(", "));

    /** Human-readable whitelist for validation error messages; derived from the enum itself. */
    public static String allowedValues() {
        return ALLOWED_VALUES;
    }
}
