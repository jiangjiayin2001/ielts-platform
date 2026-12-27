package com.ielts.platform.business.admin.practice.domain;

import com.ielts.platform.business.practice.domain.PracticeSkill;

import java.time.Instant;
import java.util.UUID;

/** Insert payload for a standalone question set created through the T58 library CRUD. */
public record AdminQuestionSetWriteRow(
        UUID id,
        String title,
        PracticeSkill skill,
        String level,
        String audioUrl,
        String instructions,
        String passageText,
        Integer durationSeconds,
        String scene,
        String sourceLabel,
        Instant createdAt
) {
}
