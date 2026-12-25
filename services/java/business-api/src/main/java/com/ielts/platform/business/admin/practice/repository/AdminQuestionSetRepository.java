package com.ielts.platform.business.admin.practice.repository;

import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetListRow;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetQuestionBriefRow;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence boundary for administrator question-set library (T42 / T45). */
public interface AdminQuestionSetRepository {

    List<AdminQuestionSetListRow> findQuestionSets(
            String skill,
            UUID paperId,
            String pattern,
            Boolean published,
            int limit,
            int offset
    );

    long countQuestionSets(String skill, UUID paperId, String pattern, Boolean published);

    Optional<AdminQuestionSetListRow> findQuestionSet(UUID questionSetId);

    int updateQuestionSet(
            UUID questionSetId,
            String title,
            String scene,
            String difficulty,
            boolean published,
            int sortOrder,
            String partLabel,
            String instructions,
            String passageText,
            String sourceLabel,
            String audioUrl,
            String level,
            Instant updatedAt
    );

    /** Read-only briefs (number, type, prompt excerpt) ordered by seq ascending. */
    List<AdminQuestionSetQuestionBriefRow> findQuestionBriefs(UUID questionSetId);

    /** Deletes every question row of the set (must run before {@link #deleteQuestionSet}). */
    int deleteQuestions(UUID questionSetId);

    /** Deletes the question-set row itself; returns 0 when no row matched. */
    int deleteQuestionSet(UUID questionSetId);
}
