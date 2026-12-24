package com.ielts.platform.business.admin.practice.domain;

import com.ielts.platform.business.practice.domain.PracticeSkill;

import java.time.Instant;
import java.util.UUID;

/**
 * One question set row as seen by administrator content management. {@code questionCount} is
 * computed by SQL (never stored) so it stays accurate after questions are appended.
 *
 * <p>{@code level} is the real {@link AdminQuestionSetLevel} value (V12 column is NOT NULL); it is
 * stored and returned without any sentinel translation. {@code audioUrl} is the optional relative
 * address of a self-made listening audio file (V14 column, nullable).
 */
public record AdminQuestionSetRow(
        UUID id,
        String title,
        PracticeSkill skill,
        String level,
        String audioUrl,
        AdminPracticeLicenseStatus licenseStatus,
        int questionCount,
        Instant createdAt
) {
}
