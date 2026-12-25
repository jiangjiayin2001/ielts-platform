package com.ielts.platform.business.admin.practice.repository;

import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetRow;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionType;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence boundary for administrator question-bank management. */
public interface AdminPracticeRepository {

    /** Bounded list of question sets, optionally filtered by an already-escaped title LIKE pattern. */
    List<AdminQuestionSetRow> findQuestionSets(String pattern, int limit);

    Optional<AdminQuestionSetRow> findQuestionSet(UUID questionSetId);

    /** Row-level lock on one question set; must be called inside a transaction. */
    Optional<AdminQuestionSetRow> lockQuestionSet(UUID questionSetId);

    /** Questions of one set ordered by seq ascending. */
    List<QuestionRow> findQuestions(UUID questionSetId);

    /** One question scoped to its parent set; empty when the id belongs to another set or is unknown. */
    Optional<QuestionRow> findQuestion(UUID questionSetId, UUID questionId);

    /** Highest existing seq for the set, or 0 when the set has no questions. */
    int findMaxSeq(UUID questionSetId);

    void createQuestionSet(AdminQuestionSetRow questionSet);

    void createQuestion(UUID questionSetId, QuestionRow question, Instant createdAt);

    /** Updates type/content/answer/explanation of one question; seq is left untouched. */
    void updateQuestion(
            UUID questionSetId,
            UUID questionId,
            QuestionType type,
            String contentJson,
            String answerJson,
            String explanationJson);

    /** True when at least one learner answer row still references the question. */
    boolean questionHasAnswers(UUID questionId);

    /** Deletes one question scoped to its parent set. */
    void deleteQuestion(UUID questionSetId, UUID questionId);

    /**
     * Compacts the seq of every remaining question whose seq is greater than {@code deletedSeq} by
     * shifting them down by one, using {@code offset} as a temporary gap so the unique key
     * {@code (question_set_id, seq)} is never violated mid-update.
     */
    void compactSeqsAfterDelete(UUID questionSetId, int deletedSeq, int offset);
}
