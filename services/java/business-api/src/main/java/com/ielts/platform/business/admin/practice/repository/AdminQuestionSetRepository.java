package com.ielts.platform.business.admin.practice.repository;

import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetListRow;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetQuestionBriefRow;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetWriteRow;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionType;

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

    /** T58: creates a standalone library question set. */
    void createQuestionSet(AdminQuestionSetWriteRow row);

    /** T58: full question rows of one set ordered by seq ascending. */
    List<QuestionRow> findQuestions(UUID questionSetId);

    /** T58: one full question scoped to its parent set. */
    Optional<QuestionRow> findQuestion(UUID questionSetId, UUID questionId);

    /** T58: highest seq in the set, or 0 when empty. */
    int findMaxSeq(UUID questionSetId);

    /** T58: inserts one standalone-set question (the {@code number} column stays NULL). */
    void createQuestion(UUID questionSetId, QuestionRow question, Instant createdAt);

    /** T58: updates payload and seq of one standalone-set question. */
    void updateQuestion(
            UUID questionSetId,
            UUID questionId,
            QuestionType type,
            String contentJson,
            String answerJson,
            String explanationJson,
            int seq,
            Instant updatedAt
    );

    void deleteQuestion(UUID questionSetId, UUID questionId);

    /** T58: two-phase seq compaction after deleting {@code deletedSeq}. */
    void compactSeqsAfterDelete(UUID questionSetId, int deletedSeq, int offset);

    /** T58: bumps {@code question_sets.updated_at} after a question mutation. */
    void touchQuestionSet(UUID questionSetId, Instant updatedAt);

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
