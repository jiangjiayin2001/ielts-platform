package com.ielts.platform.business.admin.practice.domain;

import com.ielts.platform.business.practice.domain.PracticeSkill;

import java.time.Instant;
import java.util.UUID;

/**
 * One row of the administrator question-set library ({@code /api/v1/admin/question-sets}).
 *
 * <p>{@code paperTitle} comes from the parent exam paper (null for standalone sets);
 * {@code sourceLabel} is the resolved provenance shown in the list (the set's own
 * {@code source_label} when filled, otherwise the parent paper's {@code source_label});
 * {@code selfSourceLabel} is the raw per-set label used to prefill the edit form.
 * {@code questionCount} is counted per set and {@code updatedAt} is the last modification time.
 *
 * <p>T45 library columns: {@code level} (A1-C2), {@code audioUrl} (nullable), {@code instructions}
 * (nullable), {@code passageText} (nullable) and {@code paperId} (non-null when the set is a part
 * of an exam paper, used to refuse deletion).
 */
public record AdminQuestionSetListRow(
        UUID id,
        String title,
        PracticeSkill skill,
        String partLabel,
        String paperTitle,
        String sourceLabel,
        String scene,
        String difficulty,
        boolean published,
        int sortOrder,
        int questionCount,
        Instant updatedAt,
        String level,
        String audioUrl,
        String instructions,
        String passageText,
        String selfSourceLabel,
        UUID paperId
) {
    /** Legacy constructor for callers/tests written before the T45 library columns existed. */
    public AdminQuestionSetListRow(
            UUID id,
            String title,
            PracticeSkill skill,
            String partLabel,
            String paperTitle,
            String sourceLabel,
            String scene,
            String difficulty,
            boolean published,
            int sortOrder,
            int questionCount,
            Instant updatedAt
    ) {
        this(id, title, skill, partLabel, paperTitle, sourceLabel, scene, difficulty, published,
                sortOrder, questionCount, updatedAt, null, null, null, null, null, null);
    }
}
