package com.ielts.platform.business.admin.practice.repository;

import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetRow;
import com.ielts.platform.business.practice.domain.QuestionRow;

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

    /** Highest existing seq for the set, or 0 when the set has no questions. */
    int findMaxSeq(UUID questionSetId);

    void createQuestionSet(AdminQuestionSetRow questionSet);

    void createQuestion(UUID questionSetId, QuestionRow question, Instant createdAt);
}
