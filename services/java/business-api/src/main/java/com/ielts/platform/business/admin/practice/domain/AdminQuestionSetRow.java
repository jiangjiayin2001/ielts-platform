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
 *
 * <p>T45 library fields (V23/V15/V20): {@code partLabel} (<=32), {@code instructions} (<=1000),
 * {@code passageText} (<=20000), {@code scene} (<=32), {@code difficulty} (EASY/MEDIUM/HARD),
 * {@code sortOrder} (0-9999), {@code published} and {@code sourceLabel} (<=64, null means follow
 * the parent exam paper).
 */
public record AdminQuestionSetRow(
        UUID id,
        String title,
        PracticeSkill skill,
        String level,
        String audioUrl,
        AdminPracticeLicenseStatus licenseStatus,
        int questionCount,
        Instant createdAt,
        String partLabel,
        String instructions,
        String passageText,
        String scene,
        String difficulty,
        int sortOrder,
        boolean published,
        String sourceLabel
) {
    /** Legacy constructor for callers/tests written before the T45 library fields existed. */
    public AdminQuestionSetRow(
            UUID id,
            String title,
            PracticeSkill skill,
            String level,
            String audioUrl,
            AdminPracticeLicenseStatus licenseStatus,
            int questionCount,
            Instant createdAt
    ) {
        this(id, title, skill, level, audioUrl, licenseStatus, questionCount, createdAt,
                null, null, null, null, null, 0, true, null);
    }
}
